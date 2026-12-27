package com.roy.royrpg.party;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.db.RoyRpgDatabase;
import com.roy.royrpg.protection.WorldGuard;
import com.roy.royrpg.quest.QuestType;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/**
 * 0.6.0 파티 시스템 서비스.
 *
 * <ul>
 *   <li>최대 {@code party.max-size}(기본 4)명 · 혼자는 솔로(1인 파티)로 XP 배율 1.0.</li>
 *   <li>저장: {@code party.persist: true}(기본)면 {@code royrpg_parties} · {@code royrpg_party_members}에 기록해
 *       재시작·재접속 후에도 파티가 유지됩니다.</li>
 *   <li>초대: <b>60초</b>({@code party.invite-expire-seconds}) 만료. 초대는 메모리에만 둡니다.</li>
 *   <li>팀킬 방지: {@code party.friendly-fire: false}(기본)면 같은 파티원 사이의 근접·투사체·스킬 피해를 막습니다.</li>
 *   <li>1타 인정 처치 XP 공유: 같은 월드(분리 월드 제외) + {@code party.share-radius}(48블록) 이내 +
 *       {@code party.require-hit: true}면 그 몹을 1대 이상 때린 파티원에게만 처치 XP를 나눕니다.
 *       배율은 <b>적격 공유 인원(처치자 포함)</b> 기준 1인 1.0 / 2인 0.75 / 3인 0.65 / 4인 0.55.</li>
 *   <li>일일 퀘스트 합산: {@code party.share-hunt-quest: true}면 같은 월드(Frontier) + 반경 이내 파티원이 잡은
 *       적대 몹 처치도 파티원의 HUNT 퀘스트 진행도 +1. {@code party.share-gather-quest: false}(기본)는 채집/농사 공유.</li>
 * </ul>
 */
public final class PartyService {
    /** 파티 하나의 상태. members는 참가 순서(joined_at)를 유지합니다. */
    public static final class Party {
        private final String partyId;
        private UUID leader;
        private final long createdAt;
        private final LinkedHashMap<UUID, Long> members = new LinkedHashMap<>();
        private final Map<UUID, String> names = new HashMap<>();

        Party(String partyId, UUID leader, long createdAt) {
            this.partyId = partyId;
            this.leader = leader;
            this.createdAt = createdAt;
        }

        public String partyId() {
            return partyId;
        }

        public UUID leader() {
            return leader;
        }

        public long createdAt() {
            return createdAt;
        }

        public boolean isLeader(UUID uuid) {
            return leader != null && leader.equals(uuid);
        }

        public boolean contains(UUID uuid) {
            return uuid != null && members.containsKey(uuid);
        }

        public int size() {
            return members.size();
        }

        /** 참가 순서(joined_at) 유지. */
        public List<UUID> memberUuids() {
            return new ArrayList<>(members.keySet());
        }
    }

    /** 파티원 한 명의 표시용 정보. player가 null이면 오프라인입니다. */
    public record PartyMate(UUID uuid, String name, boolean leader, Player player) {
        public boolean online() {
            return player != null && player.isOnline();
        }
    }

    /** 파티 명령·GUI 결과 코드. */
    public enum Result {
        CREATED, ALREADY_IN_PARTY, INVITED, TARGET_NOT_FOUND, TARGET_SELF, TARGET_IN_PARTY,
        PARTY_FULL, ALREADY_INVITED, NOT_IN_PARTY, JOINED, NO_INVITE, INVITE_EXPIRED, PARTY_GONE,
        DENIED, LEFT, LEFT_DISBANDED, LEFT_PROMOTED, KICKED, NOT_LEADER, CANNOT_KICK_SELF,
        TARGET_NOT_MEMBER, DISBANDED, CHAT_SENT
    }

    private record Invite(String partyId, UUID inviter, String inviterName, long expiresAt) {
    }

    private final RoyRPGPlugin plugin;
    private final Map<String, Party> parties = new HashMap<>();
    private final Map<UUID, String> membership = new HashMap<>();
    private final Map<UUID, Invite> invites = new HashMap<>();
    /** 0.6.0 1타 인정: 몹 UUID → 그 몹을 때린 플레이어 UUID 집합 (WeakHashMap + 몹 사망 시 정리). */
    private final Map<UUID, Set<UUID>> hitters = Collections.synchronizedMap(new WeakHashMap<>());
    /** online 플레이어 조회. 자동 검증에서는 가짜 플레이어로 바꿔 끼웁니다. */
    private volatile Function<UUID, Player> playerLookup = Bukkit::getPlayer;

    public PartyService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // 플레이어 조회 (기본 Bukkit.getPlayer, 자동 검증용 교체 가능)
    // ------------------------------------------------------------------

    /** 통합/자동 검증용 플레이어 조회 교체. null이면 기본(Bukkit.getPlayer)으로 되돌립니다. */
    public void setPlayerLookup(Function<UUID, Player> lookup) {
        this.playerLookup = lookup == null ? Bukkit::getPlayer : lookup;
    }

    /** UUID로 온라인 플레이어를 찾습니다(없으면 null). */
    public Player lookupPlayer(UUID playerId) {
        if (playerId == null) {
            return null;
        }
        Function<UUID, Player> lookup = this.playerLookup;
        try {
            return lookup == null ? null : lookup.apply(playerId);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 파티원 표시 이름: 온라인 이름 → 파티 캐시 이름 → 서버 캐시 이름 → UUID 앞 8자. */
    public String nameOf(UUID playerId) {
        if (playerId == null) {
            return "?";
        }
        Player online = lookupPlayer(playerId);
        if (online != null && online.getName() != null) {
            Party party = partyOf(playerId);
            if (party != null) {
                party.names.put(playerId, online.getName());
            }
            return online.getName();
        }
        Party party = partyOf(playerId);
        if (party != null && party.names.get(playerId) != null) {
            return party.names.get(playerId);
        }
        try {
            OfflinePlayer cached = Bukkit.getOfflinePlayer(playerId);
            if (cached != null && cached.getName() != null) {
                return cached.getName();
            }
        } catch (RuntimeException ignored) {
            // 테스트 프록시 등 오프라인 프로필 조회가 안 되는 환경
        }
        return playerId.toString().substring(0, 8);
    }

    // ------------------------------------------------------------------
    // Load / save
    // ------------------------------------------------------------------

    /** 플러그인 활성화 시 호출: party.persist가 true면 DB에서 파티를 복원하고, false면 남은 파티 기록을 지웁니다. */
    public void load() {
        parties.clear();
        membership.clear();
        invites.clear();
        hitters.clear();
        if (!plugin.rpgConfig().partyPersist()) {
            plugin.database().clearParties();
            return;
        }
        Map<String, Party> loaded = new HashMap<>();
        for (RoyRpgDatabase.PartyRow row : plugin.database().loadParties()) {
            if (row.partyId() == null || row.leaderUuid() == null) {
                continue;
            }
            loaded.put(row.partyId(), new Party(row.partyId(), row.leaderUuid(), row.createdAt()));
        }
        for (RoyRpgDatabase.PartyMemberRow member : plugin.database().loadPartyMembers()) {
            Party party = loaded.get(member.partyId());
            if (party != null && member.uuid() != null) {
                party.members.put(member.uuid(), member.joinedAt());
            }
        }
        for (Party party : loaded.values()) {
            if (party.members.isEmpty()) {
                plugin.database().deletePartyRow(party.partyId);
                continue;
            }
            if (!party.members.containsKey(party.leader)) {
                party.leader = party.members.keySet().iterator().next();
                plugin.database().updatePartyLeader(party.partyId, party.leader);
            }
            parties.put(party.partyId, party);
            for (UUID memberId : party.members.keySet()) {
                membership.put(memberId, party.partyId);
            }
        }
    }

    /** 플러그인 비활성화 시 호출: persist=false면 남은 파티 기록을 정리합니다. */
    public void onDisable() {
        if (!plugin.rpgConfig().partyPersist() && plugin.database() != null) {
            plugin.database().clearParties();
        }
    }

    private boolean persist() {
        return plugin.rpgConfig().partyPersist();
    }

    // ------------------------------------------------------------------
    // 조회
    // ------------------------------------------------------------------

    /** 이 플레이어가 속한 파티(없으면 null). */
    public Party partyOf(UUID playerId) {
        if (playerId == null) {
            return null;
        }
        String partyId = membership.get(playerId);
        return partyId == null ? null : parties.get(partyId);
    }

    public boolean inParty(UUID playerId) {
        return partyOf(playerId) != null;
    }

    /** 두 플레이어가 같은 파티인지(서로 다른 사람일 때만 true). */
    public boolean sameParty(UUID first, UUID second) {
        if (first == null || second == null || first.equals(second)) {
            return false;
        }
        Party party = partyOf(first);
        return party != null && party.contains(second);
    }

    public List<UUID> membersOf(UUID playerId) {
        Party party = partyOf(playerId);
        return party == null ? List.of() : party.memberUuids();
    }

    public int partySize(UUID playerId) {
        Party party = partyOf(playerId);
        return party == null ? 0 : party.size();
    }

    /** 리더를 맨 앞에, 나머지는 참가 순서대로. */
    public List<UUID> orderedMembers(Party party) {
        if (party == null) {
            return List.of();
        }
        List<UUID> ordered = new ArrayList<>(party.members.size());
        if (party.members.containsKey(party.leader)) {
            ordered.add(party.leader);
        }
        for (UUID memberId : party.members.keySet()) {
            if (!memberId.equals(party.leader)) {
                ordered.add(memberId);
            }
        }
        return ordered;
    }

    /** 사이드바용: 나를 제외한 다른 파티원 최대 3명(리더 우선, 참가 순서). */
    public List<PartyMate> otherMembers(Player viewer) {
        if (viewer == null) {
            return List.of();
        }
        Party party = partyOf(viewer.getUniqueId());
        if (party == null) {
            return List.of();
        }
        int limit = Math.min(3, Math.max(0, plugin.rpgConfig().partyMaxSize() - 1));
        List<PartyMate> result = new ArrayList<>();
        for (UUID memberId : orderedMembers(party)) {
            if (memberId.equals(viewer.getUniqueId())) {
                continue;
            }
            if (result.size() >= limit) {
                break;
            }
            Player member = lookupPlayer(memberId);
            result.add(new PartyMate(memberId, nameOf(memberId), party.isLeader(memberId), member));
        }
        return result;
    }

    /** GUI용: 나를 포함한 전체 파티원(리더 우선, 참가 순서, 최대 max-size명). */
    public List<PartyMate> memberViews(Player viewer) {
        if (viewer == null) {
            return List.of();
        }
        Party party = partyOf(viewer.getUniqueId());
        if (party == null) {
            return List.of();
        }
        int limit = Math.max(1, plugin.rpgConfig().partyMaxSize());
        List<PartyMate> result = new ArrayList<>();
        for (UUID memberId : orderedMembers(party)) {
            if (result.size() >= limit) {
                break;
            }
            Player member = lookupPlayer(memberId);
            result.add(new PartyMate(memberId, nameOf(memberId), party.isLeader(memberId), member));
        }
        return result;
    }

    // ------------------------------------------------------------------
    // 파티 명령 동작 (메시지도 함께 전송)
    // ------------------------------------------------------------------

    private void send(Player player, String key, Map<String, String> placeholders) {
        if (player != null) {
            Msg.send(player, plugin, key, placeholders);
        }
    }

    /** 파티 생성. 이미 파티가 있으면 실패. */
    public Result create(Player leader) {
        if (leader == null) {
            return Result.TARGET_NOT_FOUND;
        }
        if (inParty(leader.getUniqueId())) {
            send(leader, "party-already-in", Map.of());
            return Result.ALREADY_IN_PARTY;
        }
        long now = System.currentTimeMillis();
        Party party = new Party(UUID.randomUUID().toString(), leader.getUniqueId(), now);
        party.members.put(leader.getUniqueId(), now);
        party.names.put(leader.getUniqueId(), leader.getName());
        parties.put(party.partyId, party);
        membership.put(leader.getUniqueId(), party.partyId);
        invites.remove(leader.getUniqueId());
        if (persist()) {
            plugin.database().saveParty(party.partyId, party.leader, party.createdAt);
            plugin.database().addPartyMember(party.partyId, leader.getUniqueId(), now);
        }
        send(leader, "party-created", Map.of("max", String.valueOf(plugin.rpgConfig().partyMaxSize())));
        refreshParty(party);
        plugin.getLogger().info("파티 생성: " + party.partyId + " leader=" + leader.getName());
        return Result.CREATED;
    }

    /** 파티 초대(60초 만료, 최대 인원 확인). */
    public Result invite(Player actor, Player target) {
        if (actor == null) {
            return Result.TARGET_NOT_FOUND;
        }
        if (target == null) {
            send(actor, "party-target-not-found", Map.of("player", "?"));
            return Result.TARGET_NOT_FOUND;
        }
        Party party = partyOf(actor.getUniqueId());
        if (party == null) {
            send(actor, "party-not-in", Map.of());
            return Result.NOT_IN_PARTY;
        }
        if (target.getUniqueId().equals(actor.getUniqueId())) {
            send(actor, "party-invite-self", Map.of());
            return Result.TARGET_SELF;
        }
        if (inParty(target.getUniqueId())) {
            send(actor, "party-target-in-party", Map.of("player", target.getName()));
            return Result.TARGET_IN_PARTY;
        }
        int max = plugin.rpgConfig().partyMaxSize();
        if (party.size() >= max) {
            send(actor, "party-full", Map.of("max", String.valueOf(max)));
            return Result.PARTY_FULL;
        }
        long now = System.currentTimeMillis();
        long expireMillis = plugin.rpgConfig().partyInviteExpireMillis();
        Invite existing = invites.get(target.getUniqueId());
        if (existing != null && existing.expiresAt() > now) {
            send(actor, "party-invite-already", Map.of("player", target.getName()));
            return Result.ALREADY_INVITED;
        }
        long seconds = Math.max(1L, expireMillis / 1000L);
        invites.put(target.getUniqueId(), new Invite(party.partyId, actor.getUniqueId(), actor.getName(), now + expireMillis));
        send(actor, "party-invite-sent", Map.of("player", target.getName(), "seconds", String.valueOf(seconds)));
        send(target, "party-invite-received", Map.of("inviter", actor.getName(), "seconds", String.valueOf(seconds)));
        return Result.INVITED;
    }

    /** 받은 초대 수락. 만료(60초)면 INVITE_EXPIRED, 가득 찼으면 PARTY_FULL. */
    public Result accept(Player player) {
        if (player == null) {
            return Result.TARGET_NOT_FOUND;
        }
        UUID id = player.getUniqueId();
        if (inParty(id)) {
            send(player, "party-already-in", Map.of());
            return Result.ALREADY_IN_PARTY;
        }
        Invite invite = invites.get(id);
        if (invite == null) {
            send(player, "party-no-invite", Map.of());
            return Result.NO_INVITE;
        }
        long now = System.currentTimeMillis();
        if (invite.expiresAt() <= now) {
            invites.remove(id);
            send(player, "party-invite-expired", Map.of("seconds", String.valueOf(inviteSeconds())));
            return Result.INVITE_EXPIRED;
        }
        Party party = parties.get(invite.partyId());
        if (party == null) {
            invites.remove(id);
            send(player, "party-invite-gone", Map.of());
            return Result.PARTY_GONE;
        }
        int max = plugin.rpgConfig().partyMaxSize();
        if (party.size() >= max) {
            send(player, "party-full", Map.of("max", String.valueOf(max)));
            return Result.PARTY_FULL;
        }
        party.members.put(id, now);
        party.names.put(id, player.getName());
        membership.put(id, party.partyId);
        invites.remove(id);
        if (persist()) {
            plugin.database().addPartyMember(party.partyId, id, now);
        }
        Map<String, String> ph = Map.of("player", player.getName(),
                "count", String.valueOf(party.size()), "max", String.valueOf(max));
        send(player, "party-joined", ph);
        notifyParty(party, "party-join-notify", ph, id);
        refreshParty(party);
        plugin.getLogger().info("파티 참가: " + party.partyId + " member=" + player.getName() + " (" + party.size() + "/" + max + ")");
        return Result.JOINED;
    }

    /** 받은 초대 거절. */
    public Result deny(Player player) {
        if (player == null) {
            return Result.TARGET_NOT_FOUND;
        }
        Invite invite = invites.remove(player.getUniqueId());
        if (invite == null) {
            send(player, "party-no-invite", Map.of());
            return Result.NO_INVITE;
        }
        send(player, "party-denied", Map.of());
        Player inviter = lookupPlayer(invite.inviter());
        if (inviter != null && inviter.isOnline()) {
            send(inviter, "party-deny-notify", Map.of("player", player.getName()));
        }
        return Result.DENIED;
    }

    /** 파티 탈퇴: 리더가 나가면 다음 멤버에게 위임, 혼자면 해산. */
    public Result leave(Player player) {
        if (player == null) {
            return Result.TARGET_NOT_FOUND;
        }
        Party party = partyOf(player.getUniqueId());
        if (party == null) {
            send(player, "party-not-in", Map.of());
            return Result.NOT_IN_PARTY;
        }
        UUID id = player.getUniqueId();
        party.members.remove(id);
        membership.remove(id);
        if (persist()) {
            plugin.database().removePartyMember(id);
        }
        if (party.members.isEmpty()) {
            removeParty(party);
            send(player, "party-left-disbanded", Map.of());
            refreshSidebar(player);
            return Result.LEFT_DISBANDED;
        }
        send(player, "party-left", Map.of());
        if (id.equals(party.leader)) {
            UUID newLeader = party.members.keySet().iterator().next();
            party.leader = newLeader;
            if (persist()) {
                plugin.database().updatePartyLeader(party.partyId, newLeader);
            }
            notifyParty(party, "party-promoted", Map.of("player", nameOf(newLeader)), null);
            refreshParty(party);
            refreshSidebar(player);
            return Result.LEFT_PROMOTED;
        }
        notifyParty(party, "party-leave-notify", Map.of("player", player.getName()), null);
        refreshParty(party);
        refreshSidebar(player);
        return Result.LEFT;
    }

    /** 리더가 멤버를 추방합니다. */
    public Result kick(Player leader, String targetName) {
        if (leader == null) {
            return Result.TARGET_NOT_FOUND;
        }
        Party party = partyOf(leader.getUniqueId());
        if (party == null) {
            send(leader, "party-not-in", Map.of());
            return Result.NOT_IN_PARTY;
        }
        if (!party.isLeader(leader.getUniqueId())) {
            send(leader, "party-leader-only", Map.of());
            return Result.NOT_LEADER;
        }
        String wanted = targetName == null ? "" : targetName.trim();
        UUID targetId = null;
        for (UUID memberId : party.members.keySet()) {
            if (nameOf(memberId).equalsIgnoreCase(wanted) || memberId.toString().equalsIgnoreCase(wanted)) {
                targetId = memberId;
                break;
            }
        }
        if (targetId == null) {
            send(leader, "party-target-not-member", Map.of("player", wanted));
            return Result.TARGET_NOT_MEMBER;
        }
        if (targetId.equals(leader.getUniqueId())) {
            send(leader, "party-cannot-kick-self", Map.of());
            return Result.CANNOT_KICK_SELF;
        }
        String kickedName = nameOf(targetId);
        party.members.remove(targetId);
        party.names.remove(targetId);
        membership.remove(targetId);
        if (persist()) {
            plugin.database().removePartyMember(targetId);
        }
        Player target = lookupPlayer(targetId);
        if (target != null && target.isOnline()) {
            send(target, "party-kicked", Map.of());
            refreshSidebar(target);
        }
        notifyParty(party, "party-kicked-notify", Map.of("player", kickedName), null);
        refreshParty(party);
        return Result.KICKED;
    }

    /** 리더만 파티 해산. */
    public Result disband(Player leader) {
        if (leader == null) {
            return Result.TARGET_NOT_FOUND;
        }
        Party party = partyOf(leader.getUniqueId());
        if (party == null) {
            send(leader, "party-not-in", Map.of());
            return Result.NOT_IN_PARTY;
        }
        if (!party.isLeader(leader.getUniqueId())) {
            send(leader, "party-leader-only", Map.of());
            return Result.NOT_LEADER;
        }
        List<Player> onlineMembers = new ArrayList<>();
        for (UUID memberId : party.members.keySet()) {
            if (memberId.equals(leader.getUniqueId())) {
                continue;
            }
            Player member = lookupPlayer(memberId);
            if (member != null && member.isOnline()) {
                send(member, "party-disband-notify", Map.of());
                onlineMembers.add(member);
            }
        }
        removeParty(party);
        send(leader, "party-disbanded", Map.of());
        refreshSidebar(leader);
        for (Player member : onlineMembers) {
            refreshSidebar(member);
        }
        return Result.DISBANDED;
    }

    /** 파티 채팅: [파티] 닉네임: 내용. */
    public Result chat(Player player, String message) {
        if (player == null) {
            return Result.TARGET_NOT_FOUND;
        }
        Party party = partyOf(player.getUniqueId());
        if (party == null) {
            send(player, "party-not-in", Map.of());
            return Result.NOT_IN_PARTY;
        }
        String template = plugin.rpgConfig().getString("messages.party-chat-format",
                "<aqua>[파티]</aqua> <white>{player}</white><gray>:</gray> <white>{message}</white>");
        String safe = message == null ? "" : message;
        var component = Msg.parse(template, Map.of("player", player.getName(), "message", safe));
        for (UUID memberId : party.members.keySet()) {
            Player member = memberId.equals(player.getUniqueId()) ? player : lookupPlayer(memberId);
            if (member != null && member.isOnline()) {
                member.sendMessage(component);
            }
        }
        return Result.CHAT_SENT;
    }

    /** /party info 출력. */
    public void sendInfo(Player player) {
        if (player == null) {
            return;
        }
        Party party = partyOf(player.getUniqueId());
        if (party == null) {
            send(player, "party-not-in", Map.of());
            return;
        }
        int count = party.size();
        int max = plugin.rpgConfig().partyMaxSize();
        send(player, "party-info-header", Map.of(
                "count", String.valueOf(count),
                "max", String.valueOf(max),
                "multiplier", formatMultiplier(plugin.rpgConfig().partyXpMultiplier(count))));
        for (UUID memberId : orderedMembers(party)) {
            Player member = lookupPlayer(memberId);
            boolean online = member != null && member.isOnline();
            String status = (party.isLeader(memberId) ? "리더" : "파티원") + (online ? " · 온라인" : " · 오프라인");
            send(player, "party-info-entry", Map.of(
                    "mark", party.isLeader(memberId) ? "👑 " : "",
                    "name", nameOf(memberId),
                    "status", status));
        }
        send(player, "party-info-hint", Map.of());
    }

    private String inviteSeconds() {
        return String.valueOf(Math.max(1L, plugin.rpgConfig().partyInviteExpireMillis() / 1000L));
    }

    public static String formatMultiplier(double multiplier) {
        if (Math.abs(multiplier - Math.rint(multiplier)) < 1e-9) {
            return String.valueOf((int) Math.rint(multiplier));
        }
        return String.format(java.util.Locale.ROOT, "%.2f", multiplier);
    }

    /** 리더만 있는 파티/없는 파티를 정리합니다. */
    private void removeParty(Party party) {
        parties.remove(party.partyId);
        for (UUID memberId : new ArrayList<>(party.members.keySet())) {
            membership.remove(memberId);
        }
        party.members.clear();
        party.names.clear();
        if (persist()) {
            plugin.database().deletePartyRow(party.partyId);
        }
    }

    private void notifyParty(Party party, String key, Map<String, String> placeholders, UUID except) {
        for (UUID memberId : party.members.keySet()) {
            if (except != null && except.equals(memberId)) {
                continue;
            }
            Player member = lookupPlayer(memberId);
            if (member != null && member.isOnline()) {
                Msg.send(member, plugin, key, placeholders);
            }
        }
    }

    private void refreshParty(Party party) {
        for (UUID memberId : party.members.keySet()) {
            Player member = lookupPlayer(memberId);
            if (member != null && member.isOnline()) {
                refreshSidebar(member);
            }
        }
    }

    private void refreshSidebar(Player player) {
        if (player != null && plugin.sidebarHud() != null) {
            plugin.sidebarHud().refreshNow(player);
        }
    }

    // ------------------------------------------------------------------
    // 팀킬 방지
    // ------------------------------------------------------------------

    /** 같은 파티원 사이의 피해를 취소해야 하는지 (friendly-fire: false일 때만 true). */
    public boolean shouldBlockFriendlyFire(UUID attackerId, UUID victimId) {
        if (plugin.rpgConfig().partyFriendlyFire()) {
            return false;
        }
        return sameParty(attackerId, victimId);
    }

    // ------------------------------------------------------------------
    // 1타 인정 기록 (WeakHashMap<몹 UUID, 타격자 UUID 집합>)
    // ------------------------------------------------------------------

    /** 몹을 때린 플레이어를 기록합니다. */
    public void recordHit(UUID mobId, UUID playerId) {
        if (mobId == null || playerId == null) {
            return;
        }
        synchronized (hitters) {
            hitters.computeIfAbsent(mobId, k -> new LinkedHashSet<>()).add(playerId);
        }
    }

    /** 그 몹을 때린 플레이어 UUID 집합(복사본). */
    public Set<UUID> hitsOf(UUID mobId) {
        if (mobId == null) {
            return Set.of();
        }
        synchronized (hitters) {
            Set<UUID> set = hitters.get(mobId);
            return set == null ? Set.of() : new LinkedHashSet<>(set);
        }
    }

    /** 몹 사망 시 타격 기록 정리. 정리 전 기록 집합을 돌려줍니다. */
    public Set<UUID> clearHits(UUID mobId) {
        if (mobId == null) {
            return Set.of();
        }
        synchronized (hitters) {
            Set<UUID> set = hitters.remove(mobId);
            return set == null ? Set.of() : new LinkedHashSet<>(set);
        }
    }

    public int trackedMobCount() {
        synchronized (hitters) {
            return hitters.size();
        }
    }

    // ------------------------------------------------------------------
    // 처치 보상: 1타 인정 공유 XP · 파티 배율 · 동적 난이도 XP 보너스 · 퀘스트 합산
    // ------------------------------------------------------------------

    /**
     * 적대 몹 처치 시 호출(EnchantCombatListener.onDeath → MONITOR).
     * <ol>
     *   <li>처치 XP를 적격 파티원(처치자 포함)에게 배분합니다 —
     *       같은 월드(분리 월드 제외) + 반경 share-radius + (require-hit면 1타 기록) ·
     *       배율 = 파티 XP 배율(적격 인원 기준) × 동적 난이도 XP 배율.</li>
     *   <li>사냥(HUNT) 퀘스트: 처치자 + share-hunt-quest가 true면 같은 월드·반경 이내 파티원도 +1.</li>
     * </ol>
     */
    public void handleMobKill(Player killer, LivingEntity entity) {
        if (killer == null || entity == null) {
            return;
        }
        Set<UUID> hittersOfMob = clearHits(entity.getUniqueId());
        UUID killerId = killer.getUniqueId();
        Party party = partyOf(killerId);
        double radius = plugin.rpgConfig().partyShareRadius();
        boolean requireHit = plugin.rpgConfig().partyRequireHit();

        List<Player> eligible = new ArrayList<>();
        if (party == null || party.size() <= 1) {
            eligible.add(killer);
        } else {
            for (UUID memberId : party.memberUuids()) {
                if (memberId.equals(killerId)) {
                    eligible.add(killer);
                    continue;
                }
                Player member = lookupPlayer(memberId);
                if (member == null || !member.isOnline()) {
                    continue;
                }
                if (!inShareRange(member, entity, radius)) {
                    continue;
                }
                if (requireHit && !hittersOfMob.contains(memberId)) {
                    continue;
                }
                eligible.add(member);
            }
        }

        double partyMultiplier = (party == null || party.size() <= 1)
                ? 1.0 : plugin.rpgConfig().partyXpMultiplier(eligible.size());
        double scaleMultiplier = plugin.mobScalingService() == null
                ? 1.0 : plugin.mobScalingService().xpMultiplier(entity);
        // 0.7.0: 정예 처치 XP 2.0x / 보스 3.0x (특수 몹이 아니면 1.0)
        double specialMultiplier = plugin.specialMobFactory() == null
                ? 1.0 : plugin.specialMobFactory().killXpMultiplier(entity);
        double totalMultiplier = partyMultiplier * scaleMultiplier * specialMultiplier;
        for (Player member : eligible) {
            org.bukkit.inventory.ItemStack hand = member.getInventory() == null
                    ? null : member.getInventory().getItemInMainHand();
            if (hand == null) {
                continue;
            }
            WeaponCategory category = WeaponCategory.of(hand.getType());
            if (category == null) {
                continue;
            }
            plugin.weaponProficiency().addKillXp(member, category, entity.getType(), totalMultiplier);
        }

        if (plugin.questService() != null) {
            plugin.questService().onHuntKill(killer, entity);
            // 0.7.0: 정예 토벌(ELITE_HUNT) — 현상수배 소환 정예·야생 정예 둘 다 +1, 파티 share-hunt-quest 동일 적용
            plugin.questService().onEliteKill(killer, entity);
            if (party != null && party.size() > 1 && plugin.rpgConfig().partyShareHuntQuest()) {
                for (UUID memberId : party.memberUuids()) {
                    if (memberId.equals(killerId)) {
                        continue;
                    }
                    Player member = lookupPlayer(memberId);
                    if (member == null || !member.isOnline()) {
                        continue;
                    }
                    if (!inShareRange(member, entity, radius)) {
                        continue;
                    }
                    plugin.questService().onHuntKill(member, entity);
                    plugin.questService().onEliteKill(member, entity);
                }
            }
        }
    }

    /** 채집/농사 퀘스트 진행도 공유(party.share-gather-quest: true일 때만). */
    public void shareGatherProgress(Player source, QuestType type, int amount) {
        if (source == null || type == null || type == QuestType.HUNT || amount <= 0) {
            return;
        }
        if (!plugin.rpgConfig().partyShareGatherQuest()) {
            return;
        }
        Party party = partyOf(source.getUniqueId());
        if (party == null || party.size() <= 1) {
            return;
        }
        double radius = plugin.rpgConfig().partyShareRadius();
        for (UUID memberId : party.memberUuids()) {
            if (memberId.equals(source.getUniqueId())) {
                continue;
            }
            Player member = lookupPlayer(memberId);
            if (member == null || !member.isOnline()) {
                continue;
            }
            if (!sameWorldWithin(source, member, source.getLocation(), radius)) {
                continue;
            }
            plugin.questService().shareGather(member, type, amount);
        }
    }

    /** 대상(몹)의 월드가 같고 분리 월드가 아니며, 반경 이내인지. */
    private boolean inShareRange(Player member, LivingEntity entity, double radius) {
        World world = entity.getWorld();
        if (world == null || member.getWorld() == null || !world.equals(member.getWorld())) {
            return false;
        }
        if (WorldGuard.isDisabled(plugin, member)) {
            return false;
        }
        try {
            return member.getLocation().distanceSquared(entity.getLocation()) <= radius * radius;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private boolean sameWorldWithin(Player source, Player member, org.bukkit.Location center, double radius) {
        if (source.getWorld() == null || member.getWorld() == null || !source.getWorld().equals(member.getWorld())) {
            return false;
        }
        if (WorldGuard.isDisabled(plugin, member)) {
            return false;
        }
        try {
            return member.getLocation().distanceSquared(center) <= radius * radius;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
