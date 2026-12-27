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
 * 0.8.0 Frontier Wave 시작 시 RoyRPG가 발행하는 커스텀 이벤트 (RoyVisual 연동 계약).
 *
 * <p>RoyRPG는 RoyVisual에 의존하지 않습니다. RoyVisual(또는 다른 플러그인)이 이 이벤트를 수신해
 * 연출(타이틀·파티클·소리)을 실행합니다. RoyVisual이 없어도 RoyRPG는 기본 보스바와 채팅 알림으로 동작합니다.</p>
 *
 * <p>동기 이벤트이며 메인 스레드에서 호출됩니다. {@code participants}는 수정할 수 없는 복사본입니다.</p>
 */
public final class RoyWaveStartEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID waveId;
    private final World world;
    private final Location center;
    private final UUID starterId;
    private final Set<UUID> participants;
    private final int totalWaves;
    private final int timeLimitSeconds;

    public RoyWaveStartEvent(UUID waveId, World world, Location center, UUID starterId,
                             Set<UUID> participants, int totalWaves, int timeLimitSeconds) {
        this.waveId = waveId;
        this.world = world;
        this.center = center == null ? null : center.clone();
        this.starterId = starterId;
        this.participants = participants == null ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(participants));
        this.totalWaves = totalWaves;
        this.timeLimitSeconds = timeLimitSeconds;
    }

    /** 이번 Wave 세션의 고유 ID (Start·Step·Boss·End가 같은 값을 공유합니다). */
    public @NotNull UUID getWaveId() {
        return waveId;
    }

    /** Wave가 진행되는 월드 (Frontier). */
    public @Nullable World getWorld() {
        return world;
    }

    /** Wave 중심 좌표 (시작 위치 복사본). */
    public @Nullable Location getCenter() {
        return center == null ? null : center.clone();
    }

    /** 뿔피리를 사용해 시작한 플레이어의 UUID. */
    public @Nullable UUID getStarterId() {
        return starterId;
    }

    /** 참가자 UUID 집합 (시작자 + 같은 월드·반경 내 파티원). 수정 불가 복사본. */
    public @NotNull Set<UUID> getParticipants() {
        return participants;
    }

    /** 총 웨이브 수 (기본 5). */
    public int getTotalWaves() {
        return totalWaves;
    }

    /** 전체 제한 시간(초). */
    public int getTimeLimitSeconds() {
        return timeLimitSeconds;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
