package com.roy.royrpg.enchants;

import com.roy.roycore.util.SoundResolver;
import com.roy.royrpg.RoyRPGPlugin;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/**
 * 0.3.0 경보(투구) — 주변 적대 몹 접근 알림.
 *
 * <p>Paper 26.3에는 플레이어별 발광 API가 없고 {@code Entity#setGlowing}은 서버 전원에게 공유되므로,
 * <b>개인 전용 파티클({@code player.spawnParticle}) + 개인 전용 소리({@code player.playSound})</b> 펄스로 알립니다.
 * 절대 {@code setGlowing}을 사용하지 않습니다.</p>
 *
 * <ul>
 *   <li>{@code enchants.alert.poll-ticks} 주기(기본 10틱 = 0.5초)로 경보 투구를 쓴 플레이어만 검사</li>
 *   <li>직전 폴링에 없던 적대 몹({@link Enemy})이 {@code radius} 안에 새로 들어오면 1회 펄스</li>
 *   <li>플레이어+몹 쌍마다 {@code silence-seconds}(기본 15초) 침묵 — 나갔다 다시 들어와도 스팸 없음</li>
 * </ul>
 */
public final class AlertService implements Listener {
    private final RoyRPGPlugin plugin;
    private final Map<UUID, Set<UUID>> inside = new ConcurrentHashMap<>();
    private BukkitTask task;

    public AlertService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        long interval = Math.max(2L, plugin.rpgConfig().enchantInt("alert", "poll-ticks", 10));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        inside.clear();
    }

    private void tick() {
        if (Bukkit.getOnlinePlayers().isEmpty()) {
            inside.clear();
            return;
        }
        Set<UUID> online = new HashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            online.add(player.getUniqueId());
            scan(player);
        }
        inside.keySet().removeIf(id -> !online.contains(id));
    }

    /**
     * 한 플레이어의 주변 적대 몹을 검사합니다. 직전 검사 스냅샷에 없던 적대 몹({@link Enemy})이 반경 안에
     * 새로 들어오면 1회 개인 전용 펄스를 보내고, 플레이어+몹 쌍마다 {@code silence-seconds} 동안 다시 알리지 않습니다.
     * 경보 투구를 쓰지 않은 플레이어는 스냅샷을 지웁니다.
     */
    public void scan(Player player) {
        if (player == null) {
            return;
        }
        UUID playerId = player.getUniqueId();
        double radius = Math.max(1.0, plugin.rpgConfig().enchantDouble("alert", "radius", 12.0));
        double radiusSq = radius * radius;
        int particles = Math.max(1, plugin.rpgConfig().enchantInt("alert", "particles", 12));
        long silenceMillis = (long) (Math.max(0.0, plugin.rpgConfig().enchantDouble("alert", "silence-seconds", 15.0)) * 1000.0);
        Sound sound = SoundResolver.resolve(plugin.getLogger(),
                plugin.rpgConfig().getString("enchants.alert.sound", "BLOCK_NOTE_BLOCK_PLING"),
                Sound.BLOCK_NOTE_BLOCK_PLING);
        float volume = (float) Math.max(0.0, plugin.rpgConfig().enchantDouble("alert", "volume", 0.7));
        float pitch = (float) plugin.rpgConfig().enchantDouble("alert", "pitch", 1.6);

        ItemStack helmet = player.getInventory() == null ? null : player.getInventory().getHelmet();
        if (helmet == null || !plugin.enchantBooks().hasEnchant(helmet, SpecialEnchant.ALERT)) {
            inside.remove(playerId);
            return;
        }
        Set<UUID> now = new HashSet<>();
        for (Entity entity : player.getNearbyEntities(radius, radius, radius)) {
            if (!(entity instanceof Enemy) || entity.isDead() || !entity.isValid()) {
                continue;
            }
            if (entity.getWorld() != player.getWorld()) {
                continue;
            }
            if (entity.getLocation().distanceSquared(player.getLocation()) > radiusSq) {
                continue;
            }
            now.add(entity.getUniqueId());
        }
        Set<UUID> previous = inside.getOrDefault(playerId, Set.of());
        for (UUID mobId : now) {
            if (previous.contains(mobId)) {
                continue; // 계속 반경 안에 있던 몹은 무시
            }
            if (!plugin.combatState().tryGate("alert:" + playerId + ":" + mobId, silenceMillis)) {
                continue; // 같은 몹 재접근 침묵
            }
            Entity mob = Bukkit.getEntity(mobId);
            if (mob == null) {
                continue;
            }
            pulse(player, mob, particles, sound, volume, pitch);
        }
        inside.put(playerId, now);
    }

    /** 개인 전용 알림 펄스: 이 플레이어에게만 보이는 파티클 + 이 플레이어에게만 들리는 소리. */
    private void pulse(Player player, Entity mob, int particles, Sound sound, float volume, float pitch) {
        Location at = mob.getLocation().add(0, Math.max(0.2, mob.getHeight() * 0.6), 0);
        try {
            player.spawnParticle(Particle.ELECTRIC_SPARK, at, particles, 0.35, 0.5, 0.35, 0.0);
            player.spawnParticle(Particle.GLOW, at, Math.max(1, particles / 3), 0.3, 0.4, 0.3, 0.0);
        } catch (RuntimeException ignored) {
            // 파티클 오류가 알림 자체를 막지 않게 합니다.
        }
        if (sound != null && volume > 0.0f) {
            player.playSound(player.getLocation(), sound, volume, pitch);
        }
    }

    /** 퇴장한 플레이어의 스냅샷 정리. */
    public void clearPlayer(UUID playerId) {
        inside.remove(playerId);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clearPlayer(event.getPlayer().getUniqueId());
    }

    /** 현재 스냅샷 크기(검증용). */
    public int trackedPlayers() {
        return inside.size();
    }
}
