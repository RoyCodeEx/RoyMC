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
 * 0.8.0 Frontier Wave 종료 이벤트 (RoyVisual 연동 계약).
 *
 * <p>클리어·전멸·시간 초과·전원 이탈·취소(관리자 중지·서버 종료) 중 하나로 끝날 때 정확히 1번 발행됩니다.
 * 이 시점에 잔여 Wave 몹은 모두 제거되고 보스바는 정리됩니다.</p>
 */
public final class RoyWaveEndEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    /** Wave 종료 사유. */
    public enum Result {
        /** 모든 웨이브 돌파. */
        CLEARED,
        /** 참가자 전원 사망(전멸). */
        FAILED_DEAD,
        /** 제한 시간 초과. */
        FAILED_TIMEOUT,
        /** 참가자 전원 이탈(반경 초과 유예 만료·전원 오프라인). */
        FAILED_LEFT,
        /** 관리자 중지(/royrpg wave stop) 또는 서버 종료(onDisable). */
        CANCELLED
    }

    private final UUID waveId;
    private final World world;
    private final Location center;
    private final Set<UUID> participants;
    private final Result result;
    private final int clearedWaves;
    private final int totalWaves;

    public RoyWaveEndEvent(UUID waveId, World world, Location center, Set<UUID> participants,
                           Result result, int clearedWaves, int totalWaves) {
        this.waveId = waveId;
        this.world = world;
        this.center = center == null ? null : center.clone();
        this.participants = participants == null ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(participants));
        this.result = result;
        this.clearedWaves = clearedWaves;
        this.totalWaves = totalWaves;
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

    public @NotNull Result getResult() {
        return result;
    }

    /** 클리어한 웨이브 수 (실패 시에도 그때까지 클리어한 수). */
    public int getClearedWaves() {
        return clearedWaves;
    }

    public int getTotalWaves() {
        return totalWaves;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
