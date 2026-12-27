package com.roy.royrpg.api.event;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 0.8.0 Frontier Wave 보스 등장 이벤트 (RoyVisual 연동 계약).
 *
 * <p>마지막(보스) 웨이브에서 BOSS 몹이 실제로 스폰된 직후 1마리당 1번 발행됩니다.</p>
 */
public final class RoyWaveBossEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID waveId;
    private final World world;
    private final Location center;
    private final Set<UUID> participants;
    private final Entity boss;
    private final String displayName;
    private final double maxHp;

    public RoyWaveBossEvent(UUID waveId, World world, Location center, Set<UUID> participants,
                            Entity boss, String displayName, double maxHp) {
        this.waveId = waveId;
        this.world = world;
        this.center = center == null ? null : center.clone();
        this.participants = participants == null ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(participants));
        this.boss = boss;
        this.displayName = displayName;
        this.maxHp = maxHp;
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

    /** 스폰된 보스 엔티티. */
    public @Nullable Entity getBoss() {
        return boss;
    }

    /** 보스 표시 이름 (색상 코드 없는 일반 텍스트). */
    public @Nullable String getDisplayName() {
        return displayName;
    }

    /** 보스 최대 체력 (MAX_HEALTH 속성 값 · 스케일 적용 후). */
    public double getMaxHp() {
        return maxHp;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
