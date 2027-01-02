package com.roy.roycore.grave;

import com.roy.roycore.RoyCorePlugin;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/**
 * 1.8.2 묘비 추적 — 1초(20틱) actionbar 안내 + 부활 시 최신 OPEN 묘비 자동 추적.
 *
 * <p>기본 UX는 actionbar(인벤 아이템 없음)입니다. 추적 대상이 바뀌거나 해제되면
 * {@code trackingHook}(RoyVisual 0.2.2 개인 전용 방향 홀로그램)에 즉시 알립니다.</p>
 */
public final class GraveTracker {
    private final RoyCorePlugin plugin;
    private final GraveService service;
    private final Map<UUID, Long> targets = new HashMap<>();
    private volatile Consumer<UUID> hook;
    /** 추적자 조회(기본 Bukkit.getPlayer · 테스트·진단에서 주입 가능). */
    private volatile Function<UUID, Player> playerLookup = Bukkit::getPlayer;

    public GraveTracker(RoyCorePlugin plugin, GraveService service) {
        this.plugin = plugin;
        this.service = service;
    }

    public void setHook(Consumer<UUID> hook) {
        this.hook = hook;
    }

    public void setPlayerLookup(Function<UUID, Player> lookup) {
        this.playerLookup = lookup == null ? Bukkit::getPlayer : lookup;
    }

    public boolean isTracking(UUID playerId) {
        return playerId != null && targets.containsKey(playerId);
    }

    public Long trackingId(UUID playerId) {
        return playerId == null ? null : targets.get(playerId);
    }

    public int trackedCount() {
        return targets.size();
    }

    /** GUI·명령에서 추적 대상 설정. OPEN 묘비가 아니면 false. */
    public boolean track(Player player, long graveId, boolean notify) {
        GraveRecord grave = service.openMeta(graveId);
        if (grave == null) {
            if (notify) {
                plugin.configManager().send(player, "grave-claim-none", Map.of());
            }
            return false;
        }
        if (!grave.ownerUuid().equals(player.getUniqueId())) {
            if (notify) {
                plugin.configManager().send(player, "grave-track-none", Map.of());
            }
            return false;
        }
        targets.put(player.getUniqueId(), graveId);
        notifyHook(player.getUniqueId());
        if (notify) {
            plugin.configManager().send(player, "grave-track-set", Map.of(
                    "id", String.valueOf(grave.id()),
                    "remaining", GraveConfig.formatRemaining(grave.remainingMillis(System.currentTimeMillis()))));
        }
        return true;
    }

    public void trackQuietly(UUID playerId, long graveId) {
        targets.put(playerId, graveId);
        notifyHook(playerId);
    }

    /** 추적 해제. 반환값: 실제로 추적 중이었는지. */
    public boolean untrack(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        boolean removed = targets.remove(playerId) != null;
        if (removed) {
            notifyHook(playerId);
        }
        return removed;
    }

    public void clear(UUID playerId) {
        if (playerId != null && targets.remove(playerId) != null) {
            notifyHook(playerId);
        }
    }

    public void clearAll() {
        targets.clear();
    }

    /** 회수·만료·이관 등으로 묘비가 OPEN이 아니게 되면 그 묘비를 추적하던 모든 대상을 해제합니다. */
    public void onGraveClosed(long graveId) {
        List<UUID> affected = new ArrayList<>();
        for (Map.Entry<UUID, Long> entry : targets.entrySet()) {
            if (entry.getValue() != null && entry.getValue() == graveId) {
                affected.add(entry.getKey());
            }
        }
        for (UUID uuid : affected) {
            targets.remove(uuid);
            notifyHook(uuid);
        }
    }

    /** 부활 시 최신 OPEN 묘비를 자동 추적(설정 tracker.auto-track-on-respawn). */
    public void onRespawn(Player player) {
        if (player == null || !service.cfg().trackerAutoTrackOnRespawn()) {
            return;
        }
        try {
            List<GraveRecord> open = service.repository().listOpenMetaByOwner(player.getUniqueId());
            if (open.isEmpty()) {
                return;
            }
            GraveRecord latest = open.get(0);
            targets.put(player.getUniqueId(), latest.id());
            notifyHook(player.getUniqueId());
        } catch (Exception ex) {
            plugin.getLogger().warning("[Grave] 부활 자동 추적 실패: " + ex);
        }
    }

    /** 20틱 주기 — 추적자에게만 actionbar. 추적자가 0명이면 작업 없음. */
    public void tick() {
        if (targets.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Long> entry : new ArrayList<>(targets.entrySet())) {
            UUID uuid = entry.getKey();
            Function<UUID, Player> lookup = playerLookup;
            Player player = lookup == null ? Bukkit.getPlayer(uuid) : lookup.apply(uuid);
            if (player == null || !player.isOnline()) {
                continue;
            }
            GraveRecord grave = service.openMeta(entry.getValue() == null ? -1L : entry.getValue());
            if (grave == null) {
                targets.remove(uuid);
                notifyHook(uuid);
                continue;
            }
            if (!service.cfg().trackerActionbar()) {
                continue;
            }
            try {
                sendActionbar(player, grave, now);
                if (service.cfg().trackerParticle()) {
                    spawnParticle(player, grave);
                }
            } catch (RuntimeException ignored) {
                // actionbar 실패는 추적 자체를 막지 않는다
            }
        }
    }

    private void sendActionbar(Player player, GraveRecord grave, long now) {
        Location ploc = player.getLocation();
        String remaining = GraveConfig.formatRemaining(grave.remainingMillis(now));
        if (ploc.getWorld() != null && ploc.getWorld().getName().equals(grave.world())) {
            double dx = (grave.x() + 0.5) - ploc.getX();
            double dy = grave.y() - ploc.getY();
            double dz = (grave.z() + 0.5) - ploc.getZ();
            int distance = (int) Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));
            Map<String, String> ph = new HashMap<>();
            ph.put("id", String.valueOf(grave.id()));
            ph.put("distance", String.valueOf(distance));
            ph.put("up", String.valueOf(Math.max(0, (int) Math.round(dy))));
            ph.put("down", String.valueOf(Math.max(0, (int) Math.round(-dy))));
            ph.put("remaining", remaining);
            ph.put("direction", direction(dx, dz));
            ph.put("world", grave.world());
            ph.put("x", String.valueOf(grave.x()));
            ph.put("y", String.valueOf(grave.y()));
            ph.put("z", String.valueOf(grave.z()));
            player.sendActionBar(plugin.configManager().rawMsg("grave-track-actionbar", ph));
        } else if (service.cfg().compassActionbarOtherWorld()) {
            Map<String, String> ph = new HashMap<>();
            ph.put("id", String.valueOf(grave.id()));
            ph.put("world", grave.world());
            ph.put("x", String.valueOf(grave.x()));
            ph.put("y", String.valueOf(grave.y()));
            ph.put("z", String.valueOf(grave.z()));
            ph.put("remaining", remaining);
            player.sendActionBar(plugin.configManager().rawMsg("grave-track-actionbar-other-world", ph));
        }
    }

    /** 8방위 한글(북/북동/동…). */
    public static String direction(double dx, double dz) {
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        if (angle < 0) {
            angle += 360.0;
        }
        String[] names = {"북", "북동", "동", "남동", "남", "남서", "서", "북서"};
        int index = (int) Math.round(angle / 45.0) % 8;
        return names[index];
    }

    private void spawnParticle(Player player, GraveRecord grave) {
        Location eye = player.getEyeLocation();
        var dir = eye.getDirection().normalize().multiply(1.2);
        Location at = eye.clone().add(dir);
        player.spawnParticle(Particle.END_ROD, at, 2, 0.15, 0.15, 0.15, 0.0);
    }

    private void notifyHook(UUID playerId) {
        Consumer<UUID> h = hook;
        if (h == null) {
            return;
        }
        try {
            h.accept(playerId);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("[Grave] 추적 훅 처리 실패: " + ex);
        }
    }
}
