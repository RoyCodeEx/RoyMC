package com.roy.royvisual.track;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.grave.GraveApi;
import com.roy.roycore.grave.GraveTarget;
import com.roy.royvisual.RoyVisualPlugin;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * RoyVisual 0.2.2 — RoyCore 1.8.2 묘비 추적의 <b>개인 전용 방향 홀로그램</b>.
 *
 * <p>GUI·명령으로 묘비를 추적하는 동안, 걷는 플레이어의 <b>본인 화면에만</b> 보이는
 * TextDisplay(화살표 + 거리)와 ItemDisplay(ARROW, 묘비 방향)를 눈앞 {@code distance}블록 앞
 * (묘비 쪽 방향)에 띄웁니다. actionbar 추적은 RoyCore가 단독으로 담당하므로 RoyVisual이 없어도 정상 동작합니다.</p>
 *
 * <p>개인 전용: {@code setVisibleByDefault(false)} + {@code player.showEntity(plugin, entity)}.
 * 다른 플레이어에게는 보이지 않으며, {@code setPersistent(false)} + 기동 시 잔여 정리로 고스트가 남지 않습니다.
 * 월드 이동·로그아웃·사망·추적 해제·회수 완료·거리 5블록 이하 도착 시 즉시 제거합니다.</p>
 */
public final class GraveTrackVisualService implements Listener {
    public static final String TAG = "roymc_grave_track_visual";
    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private final RoyVisualPlugin plugin;
    private final Map<UUID, Visual> visuals = new HashMap<>();
    private GraveApi api;
    private BukkitTask task;

    private static final class Visual {
        final TextDisplay text;
        final ItemDisplay arrow;
        final long graveId;

        Visual(TextDisplay text, ItemDisplay arrow, long graveId) {
            this.text = text;
            this.arrow = arrow;
            this.graveId = graveId;
        }
    }

    public GraveTrackVisualService(RoyVisualPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        try {
            RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
            api = core == null ? null : core.getGraveApi();
        } catch (Throwable ignored) {
            api = null;
        }
        cleanupLeftovers();
        if (api != null) {
            Consumer<UUID> hook = this::onTrackingChanged;
            api.setTrackingHook(hook);
        }
        int interval = Math.max(1, plugin.getConfig().getInt("grave-tracking.interval-ticks", 5));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
        plugin.getLogger().info("RoyVisual 묘비 추적 홀로그램 " + (api == null ? "비활성(RoyCore 1.8.2 없음)" : "활성") + " · " + interval + "틱 간격");
    }

    public void stop() {
        if (task != null) {
            try {
                task.cancel();
            } catch (RuntimeException ignored) {
                // 이미 취소됨
            }
            task = null;
        }
        for (UUID uuid : new HashMap<>(visuals).keySet()) {
            remove(uuid);
        }
        if (api != null) {
            try {
                api.setTrackingHook(null);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    public boolean isEnabled() {
        return api != null && plugin.getConfig().getBoolean("grave-tracking.enabled", true) && api.visualTrackingEnabled();
    }

    public int activeCount() {
        return visuals.size();
    }

    /** 현재 이 플레이어에게 떠 있는 홀로그램 수(0 또는 1~2) — 테스트·진단용. */
    public int entityCount(UUID playerId) {
        Visual v = visuals.get(playerId);
        if (v == null) {
            return 0;
        }
        int n = 0;
        if (v.text != null && v.text.isValid()) {
            n++;
        }
        if (v.arrow != null && v.arrow.isValid()) {
            n++;
        }
        return n;
    }

    public Long shownGraveId(UUID playerId) {
        Visual v = visuals.get(playerId);
        return v == null ? null : v.graveId;
    }

    public String shownText(UUID playerId) {
        Visual v = visuals.get(playerId);
        if (v == null || v.text == null) {
            return null;
        }
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(v.text.text());
    }

    public Location shownLocation(UUID playerId) {
        Visual v = visuals.get(playerId);
        if (v == null || v.text == null) {
            return null;
        }
        return v.text.getLocation();
    }

    public ItemDisplay shownArrow(UUID playerId) {
        Visual v = visuals.get(playerId);
        return v == null ? null : v.arrow;
    }

    // ------------------------------------------------------------------
    // 주기 갱신 (기본 5틱 = 0.25초)
    // ------------------------------------------------------------------

    public void tick() {
        if (api == null) {
            return;
        }
        boolean on = isEnabled();
        for (Player player : Bukkit.getOnlinePlayers()) {
            updatePlayer(player, on);
        }
    }

    /** 플레이어 1명 갱신(테스트·진단에서 직접 호출 가능). */
    public void tickPlayer(Player player) {
        if (api == null || player == null) {
            return;
        }
        updatePlayer(player, isEnabled());
    }

    private void updatePlayer(Player player, boolean on) {
        {
            UUID uuid = player.getUniqueId();
            if (!on) {
                remove(uuid);
                return;
            }
            GraveTarget target;
            try {
                target = api.isEnabled() ? api.trackingTarget(uuid) : null;
            } catch (RuntimeException ex) {
                target = null;
            }
            if (target == null) {
                remove(uuid);
                return;
            }
            if (player.getWorld() == null || !player.getWorld().getName().equals(target.world())) {
                // 다른 월드 → 홀로그램 없이 actionbar 안내로 폴백
                remove(uuid);
                return;
            }
            double tx = target.x() + 0.5;
            double ty = target.y() + 1.0;
            double tz = target.z() + 0.5;
            Location eye = player.getEyeLocation();
            double dx = tx - eye.getX();
            double dy = ty - eye.getY();
            double dz = tz - eye.getZ();
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double hide = plugin.getConfig().getDouble("grave-tracking.hide-distance", 5.0);
            if (dist <= hide) {
                // 도착 — 홀로그램 제거(회수는 actionbar·우클릭으로)
                remove(uuid);
                return;
            }
            double nx = dx / dist;
            double ny = dy / dist;
            double nz = dz / dist;
            double ahead = plugin.getConfig().getDouble("grave-tracking.distance", 4.0);
            ahead = Math.max(2.5, Math.min(5.0, ahead));
            Location loc = eye.clone().add(nx * ahead, ny * ahead, nz * ahead);
            Component text = text(target, dist, player);
            render(player, target, loc, text, nx, ny, nz);
        }
    }

    private Component text(GraveTarget target, double dist, Player player) {
        String raw = plugin.getConfig().getString("grave-tracking.text",
                "<red><bold>✝</bold></red> <white>묘비 #{id}</white> <aqua>· {distance}m</aqua> <gray>({direction})</gray>");
        Location ploc = player.getLocation();
        raw = raw.replace("{id}", String.valueOf(target.id()))
                .replace("{distance}", String.valueOf((int) Math.round(dist)))
                .replace("{owner}", target.ownerName() == null ? "" : target.ownerName())
                .replace("{x}", String.valueOf(target.x()))
                .replace("{y}", String.valueOf(target.y()))
                .replace("{z}", String.valueOf(target.z()))
                .replace("{direction}", directionLabel(target.x() + 0.5 - ploc.getX(), target.z() + 0.5 - ploc.getZ()));
        try {
            return MINI.deserialize(raw);
        } catch (RuntimeException ex) {
            return Component.text(raw);
        }
    }

    private void render(Player player, GraveTarget target, Location loc, Component text, double nx, double ny, double nz) {
        UUID uuid = player.getUniqueId();
        Visual v = visuals.get(uuid);
        boolean arrowOn = plugin.getConfig().getBoolean("grave-tracking.arrow", true);
        if (v != null && (v.graveId != target.id() || !v.text.isValid() || (v.arrow != null && !v.arrow.isValid())
                || (arrowOn && v.arrow == null))) {
            remove(uuid);
            v = null;
        }
        if (v == null) {
            World world = player.getWorld();
            if (world == null) {
                return;
            }
            try {
                TextDisplay td = world.spawn(loc, TextDisplay.class, e -> {
                    e.setVisibleByDefault(false);
                    e.setPersistent(false);
                    e.setInvulnerable(true);
                    e.setGravity(false);
                    e.setSilent(true);
                    e.addScoreboardTag(TAG);
                    e.setBillboard(Display.Billboard.CENTER);
                    e.setShadowed(true);
                    e.setSeeThrough(true);
                    e.setDefaultBackground(false);
                    e.setBackgroundColor(Color.fromARGB(0x60, 0x00, 0x00, 0x00));
                    e.setViewRange(1.0F);
                    e.text(text);
                });
                player.showEntity(plugin, td);
                ItemDisplay arrow = null;
                if (arrowOn) {
                    float scale = (float) plugin.getConfig().getDouble("grave-tracking.arrow-scale", 0.8);
                    Quaternionf rot = new Quaternionf().rotationTo(new Vector3f(0F, 1F, 0F),
                            new Vector3f((float) nx, (float) ny, (float) nz));
                    arrow = world.spawn(loc, ItemDisplay.class, e -> {
                        e.setVisibleByDefault(false);
                        e.setPersistent(false);
                        e.setInvulnerable(true);
                        e.setGravity(false);
                        e.setSilent(true);
                        e.addScoreboardTag(TAG);
                        e.setItemStack(new ItemStack(Material.ARROW));
                        e.setBillboard(Display.Billboard.FIXED);
                        e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                        e.setTransformation(new Transformation(new Vector3f(0F, 0F, 0F), rot,
                                new Vector3f(scale, scale, scale), new Quaternionf()));
                    });
                    player.showEntity(plugin, arrow);
                }
                visuals.put(uuid, new Visual(td, arrow, target.id()));
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("RoyVisual 묘비 홀로그램 소환 실패: " + ex);
            }
            return;
        }
        // 기존 홀로그램 갱신(위치·문구). 5틱마다라 텔레포트 보간은 쓰지 않는다.
        try {
            if (!v.text.getLocation().getWorld().equals(loc.getWorld()) || v.text.getLocation().distanceSquared(loc) > 0.0001) {
                v.text.teleport(loc);
                if (v.arrow != null) {
                    v.arrow.teleport(loc);
                }
            }
            v.text.text(text);
        } catch (RuntimeException ex) {
            remove(uuid);
        }
    }

    private static String directionLabel(double dx, double dz) {
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        if (angle < 0) {
            angle += 360.0;
        }
        String[] names = {"북", "북동", "동", "남동", "남", "남서", "서", "북서"};
        return names[(int) Math.round(angle / 45.0) % 8];
    }

    /** 추적 대상 변경·해제(회수·만료·off·도착) 알림 — RoyCore가 메인 스레드에서 호출. 즉시 제거합니다. */
    public void onTrackingChanged(UUID playerId) {
        if (playerId == null) {
            return;
        }
        if (Bukkit.isPrimaryThread()) {
            remove(playerId);
        } else {
            Bukkit.getScheduler().runTask(plugin, () -> remove(playerId));
        }
    }

    private void remove(UUID playerId) {
        Visual v = visuals.remove(playerId);
        if (v == null) {
            return;
        }
        Player player = Bukkit.getPlayer(playerId);
        removeEntity(player, v.text);
        removeEntity(player, v.arrow);
    }

    private void removeEntity(Player viewer, Entity entity) {
        if (entity == null) {
            return;
        }
        try {
            if (viewer != null && viewer.isOnline()) {
                viewer.hideEntity(plugin, entity);
            }
        } catch (RuntimeException ignored) {
            // 이미 사라진 엔티티
        }
        try {
            entity.remove();
        } catch (RuntimeException ignored) {
            // 이미 제거됨
        }
    }

    /** 기동 시 잔여 추적 홀로그램(비영구 + 태그) 정리 — 크래시·재기동 고스트 방지. */
    private int cleanupLeftovers() {
        int removed = 0;
        for (World world : Bukkit.getWorlds()) {
            for (Entity e : world.getEntities()) {
                if (e.getScoreboardTags().contains(TAG)) {
                    e.remove();
                    removed++;
                }
            }
        }
        return removed;
    }

    // ------------------------------------------------------------------
    // 즉시 정리 이벤트
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        remove(event.getEntity().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        remove(event.getPlayer().getUniqueId());
    }
}
