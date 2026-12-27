package com.roy.royrpg.api.event;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 0.8.0 Frontier Wave 단계 전환 이벤트 (RoyVisual 연동 계약).
 *
 * <p>각 웨이브가 시작될 때({@code remainingCount} = 이번 웨이브의 남은 몹 수)와
 * 그 웨이브를 모두 처치했을 때({@code remainingCount} = 0) 각각 1번씩 발행됩니다.</p>
 *
 * <ul>
 *   <li>{@code waveIndex} — 1부터 시작하는 현재 웨이브 번호</li>
 *   <li>{@code totalWaves} — 총 웨이브 수</li>
 *   <li>{@code spawnedCount} — 이번 웨이브에서 지금까지 스폰된 몹 수 (시작 시 0 · 클리어 시 이번 웨이브 총 스폰 수)</li>
 *   <li>{@code remainingCount} — 이번 웨이브에서 아직 처치해야 할 몹 수 (스폰 대기 큐 포함)</li>
 *   <li>{@code isBossWave} — 마지막 보스 웨이브 여부</li>
 * </ul>
 */
public final class RoyWaveStepEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID waveId;
    private final World world;
    private final Location center;
    private final Set<UUID> participants;
    private final int waveIndex;
    private final int totalWaves;
    private final int spawnedCount;
    private final int remainingCount;
    private final boolean bossWave;

    public RoyWaveStepEvent(UUID waveId, World world, Location center, Set<UUID> participants,
                            int waveIndex, int totalWaves, int spawnedCount, int remainingCount, boolean isBossWave) {
        this.waveId = waveId;
        this.world = world;
        this.center = center == null ? null : center.clone();
        this.participants = participants == null ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(participants));
        this.waveIndex = waveIndex;
        this.totalWaves = totalWaves;
        this.spawnedCount = spawnedCount;
        this.remainingCount = remainingCount;
        this.bossWave = isBossWave;
    }

    public @NotNull UUID getWaveId() {
        return waveId;
    }

    public @Nullable World getWorld() {
        return world;
    }

    public @Nullable Location getCenter() {
        return center == null ? null : center.clone();
    }

    public @NotNull Set<UUID> getParticipants() {
        return participants;
    }

    /** 1부터 시작하는 현재 웨이브 번호. */
    public int getWaveIndex() {
        return waveIndex;
    }

    public int getTotalWaves() {
        return totalWaves;
    }

    public int getSpawnedCount() {
        return spawnedCount;
    }

    public int getRemainingCount() {
        return remainingCount;
    }

    public boolean isBossWave() {
        return bossWave;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
