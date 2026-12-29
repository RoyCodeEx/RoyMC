package com.roy.royvisual.tower;

import com.roy.royrpg.api.event.RoyTowerEndEvent;
import com.roy.royrpg.api.event.RoyTowerFloorEvent;
import com.roy.royrpg.api.event.RoyTowerReviveEvent;
import com.roy.royrpg.api.event.RoyTowerStartEvent;
import com.roy.royvisual.RoyVisualPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.time.Duration;
import java.util.List;

/**
 * 무한의 탑 연출 (RoyVisual)
 *
 * RoyRPG Tower 커스텀 이벤트 4종을 받아 타이틀·파티클·사운드만 실행한다.
 * Floor는 층당 1회만 발행되며 클리어 시 재발행이 없다.
 * 개인 토글(켜기/줄이기/끄기, 사운드 포함)을 따른다.
 * 0.1.1 — Tower 연출 파티클 count 3배 강화(PARTICLE_MULTIPLIER, 개인 토글 유지).
 */
public final class TowerVisualListener implements Listener {

    /** 0.1.1 — Tower 연출 파티클 3배 강화. 줄이기(2) 토글은 이 값의 1/2, 끄기(0)는 0. */
    private static final int PARTICLE_MULTIPLIER = 3;

    private final RoyVisualPlugin plugin;

    public TowerVisualListener(RoyVisualPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onStart(RoyTowerStartEvent event) {
        for (Player player : enabled(event.getParticipants())) {
            sound(player, Sound.BLOCK_END_PORTAL_SPAWN, 0.7f, 1.0f);
            burst(player, Particle.PORTAL, 40 * PARTICLE_MULTIPLIER);
        }
    }

    @EventHandler
    public void onFloor(RoyTowerFloorEvent event) {
        for (Player player : enabled(event.getParticipants())) {
            switch (event.getFloorType()) {
                case "REST" -> {
                    title(player, event.getFloor() + "층 · 쉼터",
                            event.isCheckpointSaved() ? "체크포인트 저장됨" : "잠시 쉬어가세요");
                    sound(player, Sound.BLOCK_CAMPFIRE_CRACKLE, 0.8f, 1.0f);
                    burst(player, Particle.FLAME, 20 * PARTICLE_MULTIPLIER);
                }
                case "MID_BOSS" -> {
                    title(player, event.getFloor() + "층 · 중간보스", "적 " + event.getEnemyCount() + "마리");
                    sound(player, Sound.ENTITY_WITHER_SPAWN, 0.6f, 1.3f);
                    burst(player, themeParticle(event.getTheme()), 30 * PARTICLE_MULTIPLIER);
                }
                case "BOSS" -> {
                    title(player, event.getFloor() + "층 · 보스", "적 " + event.getEnemyCount() + "마리");
                    sound(player, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.8f, 0.9f);
                    burst(player, Particle.EXPLOSION, 12 * PARTICLE_MULTIPLIER);
                    burst(player, themeParticle(event.getTheme()), 30 * PARTICLE_MULTIPLIER);
                }
                default -> {
                    title(player, event.getFloor() + "층", "적 " + event.getEnemyCount() + "마리");
                    sound(player, Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 1.0f);
                    burst(player, themeParticle(event.getTheme()), 20 * PARTICLE_MULTIPLIER);
                }
            }
        }
    }

    @EventHandler
    public void onRevive(RoyTowerReviveEvent event) {
        Player target = event.getTarget();
        if (target != null && plugin.effectToggle(target) != 0) {
            title(target, "부활!", event.getFloor() + "층 쉼터에서 다시 일어났습니다");
            sound(target, Sound.ITEM_TOTEM_USE, 0.9f, 1.0f);
            burst(target, Particle.TOTEM_OF_UNDYING, 40 * PARTICLE_MULTIPLIER);
        }
        Player reviver = event.getReviver();
        if (reviver != null && reviver != target && plugin.effectToggle(reviver) != 0) {
            sound(reviver, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.2f);
            burst(reviver, Particle.HEART, 10 * PARTICLE_MULTIPLIER);
        }
    }

    @EventHandler
    public void onEnd(RoyTowerEndEvent event) {
        for (Player player : enabled(event.getParticipants())) {
            String record = event.isNewRecord() ? " · 신기록!" : "";
            switch (event.getResult()) {
                case "WIPE" -> {
                    title(player, "전멸...", event.getReachedFloor() + "층까지 도달" + record);
                    sound(player, Sound.ENTITY_PLAYER_DEATH, 0.7f, 0.8f);
                }
                case "LEAVE" -> {
                    title(player, "탑을 떠났습니다", event.getReachedFloor() + "층까지 도달" + record);
                    sound(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 1.0f);
                }
                case "ABORT" -> {
                    title(player, "탑 중단", event.getReachedFloor() + "층까지 도달" + record);
                    sound(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
                }
                default -> {
                    title(player, "탑 종료", event.getReachedFloor() + "층까지 도달" + record);
                    sound(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 1.0f);
                }
            }
            if (event.isNewRecord()) {
                burst(player, Particle.FIREWORK, 40 * PARTICLE_MULTIPLIER);
            }
        }
    }

    private Particle themeParticle(String theme) {
        return switch (theme == null ? "" : theme) {
            case "nether" -> Particle.FLAME;
            case "ice" -> Particle.SNOWFLAKE;
            case "end" -> Particle.PORTAL;
            case "rest" -> Particle.FLAME;
            default -> Particle.SOUL_FIRE_FLAME;
        };
    }

    private List<Player> enabled(List<Player> players) {
        if (players == null) return List.of();
        return players.stream()
                .filter(p -> p != null && plugin.effectToggle(p) != 0)
                .toList();
    }

    private void title(Player player, String main, String sub) {
        player.showTitle(Title.title(
                Component.text(main),
                Component.text(sub),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(2), Duration.ofMillis(500))));
    }

    private void sound(Player player, Sound sound, float volume, float pitch) {
        player.playSound(player.getLocation(), sound, volume, pitch);
    }

    private void burst(Player player, Particle particle, int count) {
        Location at = player.getLocation();
        int n = plugin.effectToggle(player) == 2 ? Math.max(1, count / 2) : count;
        player.spawnParticle(particle, at.getX(), at.getY() + 1, at.getZ(), n, 1.5, 1.0, 1.5, 0.05);
    }
}
