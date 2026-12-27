package com.roy.royrpg.api.event;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * 0.9.0 무한의 탑 <b>층 시작</b> 이벤트 (RoyVisual 연동 계약 — 011_to뮤즈).
 *
 * <p>층이 시작될 때 <b>정확히 1회</b> 발행됩니다. 클리어 시점에는 중복 발행하지 않습니다.</p>
 *
 * <ul>
 *   <li>{@code getFloor()} — 현재 층 (1부터 무한)</li>
 *   <li>{@code getFloorType()} — "NORMAL" / "MID_BOSS" / "REST" / "BOSS"</li>
 *   <li>{@code getTheme()} — "stone" / "nether" / "ice" / "end" / "rest"</li>
 *   <li>{@code getEnemyCount()} — 이번 층의 적 수 (REST 층이면 0)</li>
 *   <li>{@code isCheckpointSaved()} — REST 층 도착으로 체크포인트가 저장되었는지</li>
 * </ul>
 */
public final class RoyTowerFloorEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final List<Player> participants;
    private final int floor;
    private final String floorType;
    private final String theme;
    private final int enemyCount;
    private final boolean checkpointSaved;

    public RoyTowerFloorEvent(List<Player> participants, int floor, String floorType, String theme,
                              int enemyCount, boolean checkpointSaved) {
        this.participants = participants == null ? List.of()
                : Collections.unmodifiableList(new ArrayList<>(participants));
        this.floor = floor;
        this.floorType = floorType;
        this.theme = theme;
        this.enemyCount = enemyCount;
        this.checkpointSaved = checkpointSaved;
    }

    /** 이 층을 진행 중인 참가자 (수정 불가 복사본). */
    public @NotNull List<Player> getParticipants() {
        return participants;
    }

    public int getFloor() {
        return floor;
    }

    /** "NORMAL" / "MID_BOSS" / "REST" / "BOSS". */
    public @NotNull String getFloorType() {
        return floorType;
    }

    /** "stone" / "nether" / "ice" / "end" / "rest". */
    public @NotNull String getTheme() {
        return theme;
    }

    /** 이번 층의 적 수 (REST 층이면 0). */
    public int getEnemyCount() {
        return enemyCount;
    }

    /** REST 층 도착으로 체크포인트가 저장되었는지. */
    public boolean isCheckpointSaved() {
        return checkpointSaved;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
