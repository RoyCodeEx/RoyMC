package com.roy.royrpg.api.event;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * 0.9.0 무한의 탑 <b>런 종료</b> 이벤트 (RoyVisual 연동 계약 — 011_to뮤즈).
 *
 * <p>전멸·나가기·관리자 중지·서버 종료 중 하나로 런이 끝날 때 <b>정확히 1회</b> 발행됩니다.
 * 이 시점에 잔여 탑 몹은 모두 제거되고 참가자는 생존 모드로 복구되어 로비로 돌아갑니다.</p>
 *
 * <ul>
 *   <li>{@code getResult()} — "WIPE"(전멸) / "LEAVE"(나가기·연결 끊김) / "ABORT"(관리자 중지) / "SHUTDOWN"(서버 종료)</li>
 *   <li>{@code getReachedFloor()} — 이번 런에서 도달한 최고 층</li>
 *   <li>{@code isNewRecord()} — 이번 런이 참가자(들)의 이전 최고 기록을 갱신했는지</li>
 * </ul>
 */
public final class RoyTowerEndEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final List<Player> participants;
    private final String result;
    private final int reachedFloor;
    private final boolean newRecord;

    public RoyTowerEndEvent(List<Player> participants, String result, int reachedFloor, boolean newRecord) {
        this.participants = participants == null ? List.of()
                : Collections.unmodifiableList(new ArrayList<>(participants));
        this.result = result;
        this.reachedFloor = reachedFloor;
        this.newRecord = newRecord;
    }

    /** 런에 참여 중인 온라인 플레이어 (수정 불가 복사본). */
    public @NotNull List<Player> getParticipants() {
        return participants;
    }

    /** "WIPE" / "LEAVE" / "ABORT" / "SHUTDOWN". */
    public @NotNull String getResult() {
        return result;
    }

    /** 이번 런에서 도달한 최고 층. */
    public int getReachedFloor() {
        return reachedFloor;
    }

    /** 이번 런이 이전 최고 기록을 갱신했는지. */
    public boolean isNewRecord() {
        return newRecord;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
