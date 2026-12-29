package com.roy.royvisual.wave;

import com.roy.royrpg.api.event.RoyWaveBossEvent;
import com.roy.royrpg.api.event.RoyWaveEndEvent;
import com.roy.royrpg.api.event.RoyWaveStartEvent;
import com.roy.royrpg.api.event.RoyWaveStepEvent;
import com.roy.royvisual.RoyVisualPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

/**
 * Wave 연출 (RoyVisual 1차)
 *
 * RoyRPG 커스텀 이벤트 4종을 받아 타이틀·파티클·사운드만 실행한다.
 * 상태 판단은 하지 않으며, 보스바·액션바 HUD는 만들지 않는다.
 * 개인 토글(켜기/줄이기/끄기, 사운드 포함)을 따른다.
 * 0.1.1 — Wave 연출 파티클 count 3배 강화(PARTICLE_MULTIPLIER, 개인 토글 유지).
 */
public final class WaveVisualListener implements Listener {

    /** 0.1.1 — Wave 연출 파티클 3배 강화. 줄이기(2) 토글은 이 값의 1/2, 끄기(0)는 0. */
    private static final int PARTICLE_MULTIPLIER = 3;

    private final RoyVisualPlugin plugin;

    public WaveVisualListener(RoyVisualPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onStart(RoyWaveStartEvent event) {
        for (Player player : participants(event.getParticipants())) {
            title(player, "웨이브가 몰려옵니다",
                    "총 " + event.getTotalWaves() + "웨이브 · 제한 " + event.getTimeLimitSeconds() + "초");
            sound(player, Sound.EVENT_RAID_HORN, 1.0f, 1.0f);
            ring(player, event.getCenter(), Particle.FLAME, 40 * PARTICLE_MULTIPLIER);
        }
    }

    @EventHandler
    public void onStep(RoyWaveStepEvent event) {
        if (event.getRemainingCount() == 0) return; // 클리어 시점 Step 연출 생략
        for (Player player : participants(event.getParticipants())) {
            if (event.isBossWave()) {
                title(player, "마지막 웨이브", "보스가 다가옵니다");
                sound(player, Sound.ENTITY_WITHER_SPAWN, 0.7f, 1.2f);
            } else {
                title(player, "제 " + event.getWaveIndex() + " / " + event.getTotalWaves() + " 웨이브",
                        "적 " + event.getRemainingCount() + "마리");
                sound(player, Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1.0f);
            }
            ring(player, event.getCenter(), Particle.SOUL_FIRE_FLAME, 24 * PARTICLE_MULTIPLIER);
        }
    }

    @EventHandler
    public void onBoss(RoyWaveBossEvent event) {
        String name = event.getDisplayName() != null ? event.getDisplayName() : "보스";
        Location at = event.getBoss() != null ? event.getBoss().getLocation() : event.getCenter();
        for (Player player : participants(event.getParticipants())) {
            title(player, "보스 등장", name);
            sound(player, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.8f, 0.9f);
            burst(player, at, Particle.EXPLOSION, 12 * PARTICLE_MULTIPLIER);
            burst(player, at, Particle.SOUL, 30 * PARTICLE_MULTIPLIER);
        }
    }

    @EventHandler
    public void onEnd(RoyWaveEndEvent event) {
        for (Player player : participants(event.getParticipants())) {
            switch (event.getResult()) {
                case CLEARED -> {
                    title(player, "웨이브 클리어!", event.getClearedWaves() + " / " + event.getTotalWaves() + " 웨이브 완료");
                    sound(player, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
                    burst(player, player.getLocation(), Particle.FIREWORK, 40 * PARTICLE_MULTIPLIER);
                }
                case FAILED_DEAD -> {
                    title(player, "전멸...", event.getClearedWaves() + "웨이브까지 버텼습니다");
                    sound(player, Sound.ENTITY_PLAYER_DEATH, 0.7f, 0.8f);
                }
                case FAILED_TIMEOUT -> {
                    title(player, "시간 초과", event.getClearedWaves() + "웨이브까지 버텼습니다");
                    sound(player, Sound.BLOCK_BELL_USE, 0.8f, 0.7f);
                }
                case FAILED_LEFT -> {
                    title(player, "웨이브 종료", "참가자가 모두 이탈했습니다");
                    sound(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.8f);
                }
                case CANCELLED -> {
                    title(player, "웨이브 취소", "");
                    sound(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 1.0f);
                }
            }
        }
    }

    private Iterable<Player> participants(Set<UUID> ids) {
        java.util.List<Player> players = new java.util.ArrayList<>();
        if (ids == null) return players;
        for (UUID id : ids) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && plugin.effectToggle(player) != 0) {
                players.add(player);
            }
        }
        return players;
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

    /** 중심에서 퍼지는 링 파티클 (예고·단계 전환) */
    private void ring(Player player, Location center, Particle particle, int count) {
        if (center == null) return;
        int n = scaled(player, count);
        for (int i = 0; i < n; i++) {
            double angle = 2 * Math.PI * i / n;
            double x = center.getX() + Math.cos(angle) * 6;
            double z = center.getZ() + Math.sin(angle) * 6;
            player.spawnParticle(particle, x, center.getY() + 1, z, 1, 0, 0.2, 0, 0.01);
        }
    }

    /** 한 지점에서 터지는 파티클 (보스 등장·클리어) */
    private void burst(Player player, Location at, Particle particle, int count) {
        if (at == null) return;
        player.spawnParticle(particle, at.getX(), at.getY() + 1, at.getZ(),
                scaled(player, count), 1.5, 1.0, 1.5, 0.05);
    }

    private int scaled(Player player, int count) {
        return plugin.effectToggle(player) == 2 ? Math.max(1, count / 2) : count;
    }
}
