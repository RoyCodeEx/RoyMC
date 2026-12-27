package com.roy.roycore.attendance;

import com.roy.roycore.RoyCorePlugin;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.scheduler.BukkitTask;

/**
 * 접속 시 출석 달력 GUI 자동 오픈 관리.
 *
 * <p>리소스팩을 강제로 받는 서버에서는 접속 직후 화면이 한 번 새로고침되므로, 접속 시간 기준의
 * 고정 지연으로 열면 화면 전환에 가려질 수 있습니다. 그래서 기본 모드({@code resource_pack})는
 * {@link PlayerResourcePackStatusEvent}로 리소스팩 최종 상태가 확정된 뒤
 * {@code after-pack-delay-ticks} 만큼 기다렸다가, 당일 보상을 아직 안 받은 플레이어에게만
 * 한 번 열어 줍니다. 리소스팩 이벤트가 끝내 오지 않으면 {@code fallback-delay-ticks} 뒤에 엽니다.</p>
 *
 * <ul>
 *   <li>{@code mode: resource_pack} (기본) — 리소스팩 최종 상태 + after-pack-delay, 폴백 fallback-delay</li>
 *   <li>{@code mode: delay} — 접속 후 delay-ticks 뒤 바로 열기</li>
 *   <li>{@code mode: off} — 자동 오픈 안 함</li>
 * </ul>
 */
public final class AttendanceCalendarAutoOpen implements Listener {
    public static final String MODE_RESOURCE_PACK = "resource_pack";
    public static final String MODE_DELAY = "delay";
    public static final String MODE_OFF = "off";

    /** 리소스팩 처리가 끝났다고 볼 수 있는 최종 상태들. ACCEPTED/DOWNLOADED는 중간 상태라 기다립니다. */
    private static final Set<PlayerResourcePackStatusEvent.Status> TERMINAL_STATUSES = EnumSet.of(
            PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED,
            PlayerResourcePackStatusEvent.Status.DECLINED,
            PlayerResourcePackStatusEvent.Status.FAILED_DOWNLOAD,
            PlayerResourcePackStatusEvent.Status.INVALID_URL,
            PlayerResourcePackStatusEvent.Status.DISCARDED,
            PlayerResourcePackStatusEvent.Status.FAILED_RELOAD
    );

    private final RoyCorePlugin plugin;
    private final AttendanceService attendanceService;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    private volatile String mode = MODE_RESOURCE_PACK;
    private volatile int afterPackDelayTicks = 20;
    private volatile int delayTicks = 80;
    private volatile int fallbackDelayTicks = 200;

    private static final class Session {
        private final UUID playerId;
        private final String mode;
        private final Runnable openAction;
        private BukkitTask fallbackTask;
        private BukkitTask openTask;
        private boolean packHandled;
        private boolean opened;

        private Session(UUID playerId, String mode, Runnable openAction) {
            this.playerId = playerId;
            this.mode = mode;
            this.openAction = openAction;
        }
    }

    public AttendanceCalendarAutoOpen(RoyCorePlugin plugin, AttendanceService attendanceService) {
        this.plugin = plugin;
        this.attendanceService = attendanceService;
    }

    // ------------------------------------------------------------------
    // Settings
    // ------------------------------------------------------------------

    public void reload() {
        var cfg = plugin.configManager();
        String rawMode = cfg.getString("attendance.calendar.auto-open.mode", MODE_RESOURCE_PACK);
        String normalized = rawMode == null ? MODE_RESOURCE_PACK : rawMode.trim().toLowerCase(Locale.ROOT);
        if (!normalized.equals(MODE_RESOURCE_PACK) && !normalized.equals(MODE_DELAY) && !normalized.equals(MODE_OFF)) {
            plugin.getLogger().warning("attendance.calendar.auto-open.mode '" + rawMode + "'을(를) 알 수 없어 resource_pack을 사용합니다.");
            normalized = MODE_RESOURCE_PACK;
        }
        mode = normalized;
        afterPackDelayTicks = clamp(cfg.getInt("attendance.calendar.auto-open.after-pack-delay-ticks", 20), 0, 1200);
        delayTicks = clamp(cfg.getInt("attendance.calendar.auto-open.delay-ticks", 80), 0, 1200);
        fallbackDelayTicks = clamp(cfg.getInt("attendance.calendar.auto-open.fallback-delay-ticks", 200), 0, 1200);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public String mode() {
        return mode;
    }

    public int afterPackDelayTicks() {
        return afterPackDelayTicks;
    }

    public int delayTicks() {
        return delayTicks;
    }

    public int fallbackDelayTicks() {
        return fallbackDelayTicks;
    }

    // ------------------------------------------------------------------
    // Join / pack status / quit
    // ------------------------------------------------------------------

    /** 접속 시 호출됩니다. 당일 보상을 이미 받았으면 아무것도 예약하지 않습니다. */
    public void onJoin(Player player, boolean todayClaimed) {
        if (player == null) {
            return;
        }
        UUID playerId = player.getUniqueId();
        cancel(playerId);
        if (todayClaimed) {
            return;
        }
        schedule(playerId, false, () -> openForPlayer(player));
    }

    /**
     * 자동 오픈 예약의 핵심 로직. (플레이어 객체 없이도 호출 가능 — 자동 검증용)
     *
     * @param playerId     대상 플레이어
     * @param todayClaimed 오늘 보상을 이미 받았으면 true (예약하지 않음)
     * @param openAction   실제로 열 시점에 실행할 동작 (실서버에서는 달력 열기)
     */
    public void schedule(UUID playerId, boolean todayClaimed, Runnable openAction) {
        if (playerId == null) {
            return;
        }
        cancel(playerId);
        if (todayClaimed || openAction == null) {
            return;
        }
        String currentMode = mode;
        if (MODE_OFF.equals(currentMode)) {
            return;
        }
        Session session = new Session(playerId, currentMode, openAction);
        sessions.put(playerId, session);
        if (MODE_DELAY.equals(currentMode)) {
            session.openTask = Bukkit.getScheduler().runTaskLater(plugin, () -> fire(session), delayTicks);
            return;
        }
        if (fallbackDelayTicks > 0) {
            session.fallbackTask = Bukkit.getScheduler().runTaskLater(plugin, () -> fire(session), fallbackDelayTicks);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onResourcePackStatus(PlayerResourcePackStatusEvent event) {
        if (event == null || event.getPlayer() == null) {
            return;
        }
        handlePackStatus(event.getPlayer().getUniqueId(), event.getStatus());
    }

    /**
     * 리소스팩 상태 이벤트 처리. 최종 상태가 처음 한 번만 유효하며, 같은 접속에서
     * 여러 번 이벤트가 와도(또는 예약 뒤 또 와도) 중복으로 열지 않습니다.
     */
    public void handlePackStatus(UUID playerId, PlayerResourcePackStatusEvent.Status status) {
        if (playerId == null || status == null || !TERMINAL_STATUSES.contains(status)) {
            return;
        }
        Session session = sessions.get(playerId);
        if (session == null || session.opened || session.packHandled) {
            return;
        }
        if (!MODE_RESOURCE_PACK.equals(session.mode)) {
            return;
        }
        session.packHandled = true;
        cancelTask(session.fallbackTask);
        session.fallbackTask = null;
        cancelTask(session.openTask);
        session.openTask = Bukkit.getScheduler().runTaskLater(plugin, () -> fire(session), afterPackDelayTicks);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (event != null && event.getPlayer() != null) {
            cancel(event.getPlayer().getUniqueId());
        }
    }

    private void fire(Session session) {
        if (session == null || session.opened) {
            return;
        }
        if (sessions.get(session.playerId) != session) {
            // 취소되었거나 새 접속 세션으로 교체된 예약입니다.
            return;
        }
        session.opened = true;
        cancelTask(session.fallbackTask);
        session.fallbackTask = null;
        cancelTask(session.openTask);
        session.openTask = null;
        sessions.remove(session.playerId, session);
        try {
            session.openAction.run();
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "출석 달력 자동 오픈 중 오류", ex);
        }
    }

    private void openForPlayer(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        if (!player.hasPermission("roycore.attendance.use")) {
            return;
        }
        if (player.getOpenInventory().getType() != InventoryType.CRAFTING) {
            // 상자·상점 등 다른 화면을 보고 있으면 방해하지 않습니다.
            return;
        }
        if (attendanceService.isTodayClaimed(player)) {
            return;
        }
        plugin.getAttendanceCalendar().open(player);
    }

    public void cancel(UUID playerId) {
        if (playerId == null) {
            return;
        }
        Session session = sessions.remove(playerId);
        if (session != null) {
            cancelTask(session.fallbackTask);
            session.fallbackTask = null;
            cancelTask(session.openTask);
            session.openTask = null;
        }
    }

    public void cancelAll() {
        for (UUID playerId : sessions.keySet().toArray(new UUID[0])) {
            cancel(playerId);
        }
    }

    private static void cancelTask(BukkitTask task) {
        if (task != null) {
            try {
                task.cancel();
            } catch (RuntimeException ignored) {
                // 이미 끝난 작업은 무시합니다.
            }
        }
    }

    /** 예약 중인 자동 오픈 세션 수 (진단·자동 검증용). */
    public int pendingCount() {
        return sessions.size();
    }

    public boolean hasPending(UUID playerId) {
        return playerId != null && sessions.containsKey(playerId);
    }
}
