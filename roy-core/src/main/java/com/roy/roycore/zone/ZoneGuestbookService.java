package com.roy.roycore.zone;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.Text;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * 1.7.4 개인 구역 간단 방명록 · 방문 알림 서비스.
 *
 * <ul>
 *   <li><b>방문 알림</b>: 방문권으로 구역에 입장한 외부인을 {@link ZoneService#handleVisitEntry}가 감지하면
 *       주인이 온라인일 때 채팅으로 안내하고, 오프라인이면 {@code roycore_zone_visit_log}에 기록해
 *       다음 접속({@code PlayerJoinEvent}) 시 1회 요약으로 보여 줍니다.</li>
 *   <li><b>방명록</b>: 구역 안 방문객이 {@code /roycore zone sign <한 줄>}으로 남기는 1~50자 글.
 *       테이블 {@code roycore_zone_guestbook}(id, zone_id, writer_uuid, writer_name, message, created_at).
 *       길이·금칙어·30초 쿨타임을 서버에서 검사하고 구역당 최근 50건만 유지합니다.</li>
 * </ul>
 */
public final class ZoneGuestbookService {
    /** /roycore zone guestbook 한 페이지에 보여 주는 글 수. */
    public static final int PAGE_SIZE = 10;
    /** 방명록 한 줄 최대 글자 수. */
    public static final int MAX_MESSAGE_LENGTH = 50;
    /** 같은 플레이어의 방명록 연속 작성 쿨타임 기본값(초). */
    public static final int DEFAULT_COOLDOWN_SECONDS = 30;
    /** 구역당 최근 유지 개수 기본값. */
    public static final int DEFAULT_MAX_PER_ZONE = 50;

    /** 금칙어 기본 목록 — config {@code zones.guestbook.banned-words}가 있으면 그 목록을 씁니다. */
    public static final List<String> DEFAULT_BANNED_WORDS = List.of(
            "씨발", "시발", "ㅅㅂ", "개새끼", "개새기", "병신", "ㅂㅅ", "좆", "존나", "ㅈㄴ",
            "미친년", "미친놈", "엠창", "느금마", "니애미", "꺼져", "fuck", "shit", "bitch", "asshole");

    /** 방명록 한 건. */
    public record Entry(long id, int zoneId, String writerUuid, String writerName, String message, long createdAt) {
    }

    private final RoyCorePlugin plugin;
    private final Map<UUID, Long> signLastAt = new ConcurrentHashMap<>();

    public ZoneGuestbookService(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // 설정값 (config.yml · 없으면 코드 기본값)
    // ------------------------------------------------------------------

    /** 방명록 작성 쿨타임(초) — {@code zones.guestbook.cooldown-seconds}, 기본 30. */
    public long signCooldownSeconds() {
        return Math.max(0L, Math.min(3600L, plugin.configManager().getLong("zones.guestbook.cooldown-seconds", DEFAULT_COOLDOWN_SECONDS)));
    }

    /** 구역당 최근 유지 건수 — {@code zones.guestbook.max-per-zone}, 기본 50 (1~500). */
    public int maxPerZone() {
        int raw = plugin.configManager().getInt("zones.guestbook.max-per-zone", DEFAULT_MAX_PER_ZONE);
        return Math.max(1, Math.min(500, raw));
    }

    /** 금칙어 목록 — config에 키가 있으면 그 목록, 없으면 {@link #DEFAULT_BANNED_WORDS}. */
    public List<String> bannedWords() {
        if (plugin.configManager().raw() != null && plugin.configManager().raw().contains("zones.guestbook.banned-words")) {
            List<String> configured = plugin.configManager().getStringList("zones.guestbook.banned-words");
            if (configured != null) {
                return configured;
            }
        }
        return DEFAULT_BANNED_WORDS;
    }

    /** 재시작·리로드 시 메모리 쿨타임 기록을 비웁니다. */
    public void clearRuntime() {
        signLastAt.clear();
    }

    // ------------------------------------------------------------------
    // 방문 알림 (ZoneService.handleVisitEntry → 여기)
    // ------------------------------------------------------------------

    /**
     * 방문권으로 구역에 입장한 외부인을 주인에게 알립니다.
     * 주인이 온라인이면 채팅 한 줄, 오프라인이면 DB(roycore_zone_visit_log)에 기록합니다.
     */
    public void notifyVisitEntry(Player visitor, Zone zone) {
        if (visitor == null || zone == null) {
            return;
        }
        ZoneService zones = plugin.getZoneService();
        Player owner = zones == null ? null : zones.onlinePlayer(zone.ownerUuid());
        String visitorName = visitor.getName() == null ? "?" : visitor.getName();
        if (owner != null && owner.isOnline()) {
            plugin.configManager().send(owner, "zone-visit-entry-notify", Map.of(
                    "player", visitorName,
                    "zone", zone.ownerName() == null ? "?" : zone.ownerName()));
            return;
        }
        recordOfflineVisit(zone, visitor.getUniqueId(), visitorName, System.currentTimeMillis());
    }

    private void recordOfflineVisit(Zone zone, UUID visitorUuid, String visitorName, long now) {
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_zone_visit_log(zone_id, visitor_uuid, visitor_name, visited_at, notified) VALUES(?, ?, ?, ?, 0)")) {
                    ps.setInt(1, zone.id());
                    ps.setString(2, visitorUuid == null ? "" : visitorUuid.toString());
                    ps.setString(3, visitorName == null ? "?" : visitorName);
                    ps.setLong(4, now);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "구역 방문 기록 저장 실패: zone=" + zone.id(), ex);
        }
    }

    /**
     * 구역 주인 접속 시(PlayerJoinEvent): 아직 안내하지 않은 부재 중 방문 기록을 세어 1회 요약 알림을 보내고
     * 모두 안내 완료(notified = 1)로 표시합니다.
     *
     * @return 요약 알림에 포함된 방문 기록 수 (0이면 알림 없음)
     */
    public int handleOwnerJoin(Player owner) {
        if (owner == null) {
            return 0;
        }
        final String ownerUuid = owner.getUniqueId().toString();
        int pending;
        try {
            pending = plugin.getDatabaseManager().transaction(conn -> {
                int count = 0;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COUNT(*) AS cnt FROM roycore_zone_visit_log "
                                + "WHERE notified = 0 AND zone_id IN (SELECT id FROM roycore_zones WHERE owner_uuid = ?)")) {
                    ps.setString(1, ownerUuid);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            count = rs.getInt("cnt");
                        }
                    }
                }
                if (count > 0) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE roycore_zone_visit_log SET notified = 1 "
                                    + "WHERE notified = 0 AND zone_id IN (SELECT id FROM roycore_zones WHERE owner_uuid = ?)")) {
                        ps.setString(1, ownerUuid);
                        ps.executeUpdate();
                    }
                }
                return count;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "부재 중 구역 방문 기록 조회 실패", ex);
            return 0;
        }
        if (pending > 0) {
            plugin.configManager().send(owner, "zone-visit-offline-summary",
                    Map.of("count", String.valueOf(pending)));
        }
        return pending;
    }

    /** 테스트·상태 확인용: 아직 안내되지 않은 부재 중 방문 기록 수. */
    public int pendingOfflineVisits(UUID ownerUuid) {
        if (ownerUuid == null) {
            return 0;
        }
        try {
            return plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COUNT(*) AS cnt FROM roycore_zone_visit_log "
                                + "WHERE notified = 0 AND zone_id IN (SELECT id FROM roycore_zones WHERE owner_uuid = ?)")) {
                    ps.setString(1, ownerUuid.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getInt("cnt") : 0;
                    }
                }
            });
        } catch (SQLException ex) {
            return 0;
        }
    }

    // ------------------------------------------------------------------
    // 방명록 작성 (/roycore zone sign <한 줄>)
    // ------------------------------------------------------------------

    /**
     * 방문 중인 타인 구역에 방명록 한 줄을 남깁니다.
     * 구역 밖 · 본인 구역 · 권한 없음 · 길이(1~50자) · 금칙어 · 30초 쿨타임을 서버에서 검사합니다.
     */
    public ZoneService.Result sign(Player player, String rawMessage) {
        ZoneService zones = plugin.getZoneService();
        if (zones == null || player == null) {
            return ZoneService.Result.of(ZoneService.Code.DB_ERROR);
        }
        Location loc = player.getLocation();
        Zone zone = (loc == null || loc.getWorld() == null) ? null
                : zones.zoneAt(loc.getWorld(), loc.getBlockX(), loc.getBlockZ());
        if (zone == null) {
            return reject(player, zones, ZoneService.Code.SIGN_NOT_IN_ZONE, Map.of());
        }
        if (zone.isOwner(player.getUniqueId())) {
            return reject(player, zones, ZoneService.Code.SIGN_OWN_ZONE, Map.of());
        }
        if (!zones.canEnter(zone, player)) {
            return reject(player, zones, ZoneService.Code.SIGN_NO_PERMISSION, Map.of());
        }
        String message = normalizeMessage(rawMessage);
        int length = message.codePointCount(0, message.length());
        if (length < 1 || length > MAX_MESSAGE_LENGTH) {
            return reject(player, zones, ZoneService.Code.SIGN_LENGTH, Map.of(
                    "length", String.valueOf(length),
                    "max", String.valueOf(MAX_MESSAGE_LENGTH)));
        }
        if (containsBannedWord(message)) {
            return reject(player, zones, ZoneService.Code.SIGN_BANNED, Map.of());
        }
        long now = System.currentTimeMillis();
        long cooldownMs = signCooldownSeconds() * 1000L;
        Long last = signLastAt.get(player.getUniqueId());
        if (last != null && cooldownMs > 0 && now - last < cooldownMs) {
            long remainSeconds = Math.max(1L, (cooldownMs - (now - last) + 999L) / 1000L);
            return reject(player, zones, ZoneService.Code.SIGN_COOLDOWN,
                    Map.of("seconds", String.valueOf(remainSeconds)));
        }
        String writerName = player.getName() == null ? "?" : player.getName();
        final int maxKeep = maxPerZone();
        try {
            plugin.getDatabaseManager().transaction(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_zone_guestbook(zone_id, writer_uuid, writer_name, message, created_at) VALUES(?, ?, ?, ?, ?)")) {
                    ps.setInt(1, zone.id());
                    ps.setString(2, player.getUniqueId().toString());
                    ps.setString(3, writerName);
                    ps.setString(4, message);
                    ps.setLong(5, now);
                    ps.executeUpdate();
                }
                // 구역당 최근 maxKeep건만 유지 — 오래된 글부터 정리합니다.
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM roycore_zone_guestbook WHERE zone_id = ? AND id NOT IN ("
                                + "SELECT id FROM roycore_zone_guestbook WHERE zone_id = ? ORDER BY created_at DESC, id DESC LIMIT ?)")) {
                    ps.setInt(1, zone.id());
                    ps.setInt(2, zone.id());
                    ps.setInt(3, maxKeep);
                    ps.executeUpdate();
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "방명록 저장 실패: zone=" + zone.id(), ex);
            return reject(player, zones, ZoneService.Code.DB_ERROR, Map.of());
        }
        signLastAt.put(player.getUniqueId(), now);
        String safeMessage = Text.escapeTags(message);
        Map<String, String> ph = Map.of(
                "owner", zone.ownerName() == null ? "?" : zone.ownerName(),
                "length", String.valueOf(length));
        Player owner = zones.onlinePlayer(zone.ownerUuid());
        if (owner != null && owner.isOnline()) {
            plugin.configManager().send(owner, "zone-guestbook-notify-owner", Map.of(
                    "player", writerName,
                    "message", safeMessage));
        }
        plugin.configManager().send(player, "zone-sign-success", ph);
        return ZoneService.Result.ok(ph);
    }

    private static ZoneService.Result reject(Player player, ZoneService zones, ZoneService.Code code, Map<String, String> ph) {
        ZoneService.Result result = ZoneService.Result.of(code, ph);
        zones.sendResult(player, result);
        return result;
    }

    /** 한 줄 정리 — 줄바꿈·탭·제어문자는 공백으로, § 색상 기호 제거, 앞뒤 공백 제거. */
    public static String normalizeMessage(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '§') {
                continue;
            }
            if (Character.isISOControl(c) || c == '\n' || c == '\r' || c == '\t') {
                sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        return sb.toString().trim();
    }

    /** 금칙어 포함 여부 — 소문자·특수문자/공백 제거 형태로도 비교합니다. */
    public boolean containsBannedWord(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String lower = message.toLowerCase(Locale.ROOT);
        String compact = compact(lower);
        for (String word : bannedWords()) {
            if (word == null || word.isBlank()) {
                continue;
            }
            String w = word.trim().toLowerCase(Locale.ROOT);
            if (lower.contains(w)) {
                return true;
            }
            String cw = compact(w);
            if (!cw.isEmpty() && compact.contains(cw)) {
                return true;
            }
        }
        return false;
    }

    private static String compact(String input) {
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // 방명록 조회 (/roycore zone guestbook [페이지])
    // ------------------------------------------------------------------

    /** 구역 방명록 총 글 수. */
    public int countEntries(int zoneId) {
        try {
            return plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COUNT(*) AS cnt FROM roycore_zone_guestbook WHERE zone_id = ?")) {
                    ps.setInt(1, zoneId);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getInt("cnt") : 0;
                    }
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "방명록 개수 조회 실패: zone=" + zoneId, ex);
            return 0;
        }
    }

    /** 최신 글부터 limit건(offset부터) 조회. */
    public List<Entry> listEntries(int zoneId, int limit, int offset) {
        List<Entry> list = new ArrayList<>();
        try {
            plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, zone_id, writer_uuid, writer_name, message, created_at FROM roycore_zone_guestbook "
                                + "WHERE zone_id = ? ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?")) {
                    ps.setInt(1, zoneId);
                    ps.setInt(2, Math.max(1, limit));
                    ps.setInt(3, Math.max(0, offset));
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            list.add(new Entry(
                                    rs.getLong("id"),
                                    rs.getInt("zone_id"),
                                    rs.getString("writer_uuid"),
                                    rs.getString("writer_name"),
                                    rs.getString("message"),
                                    rs.getLong("created_at")));
                        }
                    }
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "방명록 조회 실패: zone=" + zoneId, ex);
        }
        return list;
    }

    /** 구역 삭제 시 그 구역 방명록·방문 기록을 함께 지웁니다 (deleteZone 트랜잭션 안에서 호출). */
    public void deleteAllForZone(java.sql.Connection conn, int zoneId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM roycore_zone_guestbook WHERE zone_id = ?")) {
            ps.setInt(1, zoneId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM roycore_zone_visit_log WHERE zone_id = ?")) {
            ps.setInt(1, zoneId);
            ps.executeUpdate();
        }
    }
}
