package com.roy.royrpg.api.event;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * 0.9.0 무한의 탑 입장 시 RoyRPG가 발행하는 커스텀 이벤트 (RoyVisual 연동 계약 — 011_to뮤즈).
 *
 * <p>탑에 입장할 때 <b>정확히 1회</b> 발행됩니다(첫 층 {@link RoyTowerFloorEvent}보다 먼저).
 * RoyRPG는 RoyVisual에 의존하지 않으며, RoyVisual이 이 이벤트를 받아 타이틀·사운드·파티클 연출을 실행합니다.</p>
 *
 * <ul>
 *   <li>{@code getParticipants()} — 입장 파티원/솔로 전체 ({@code List<Player>} · 수정 불가 복사본)</li>
 *   <li>{@code isParty()} — 파티 입장 여부 (솔로면 false)</li>
 *   <li>{@code getStartFloor()} — 시작 층 (1 또는 체크포인트 4·9·14…)</li>
 *   <li>{@code getModeLabel()} — "솔로" / "파티"</li>
 * </ul>
 */
public final class RoyTowerStartEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final List<Player> participants;
    private final boolean party;
    private final int startFloor;
    private final String modeLabel;

    public RoyTowerStartEvent(List<Player> participants, boolean party, int startFloor, String modeLabel) {
        this.participants = participants == null ? List.of()
                : Collections.unmodifiableList(new ArrayList<>(participants));
        this.party = party;
        this.startFloor = startFloor;
        this.modeLabel = modeLabel == null ? (party ? "파티" : "솔로") : modeLabel;
    }

    /** 입장 파티원/솔로 전체 (수정 불가 복사본). */
    public @NotNull List<Player> getParticipants() {
        return participants;
    }

    /** 파티 입장 여부. */
    public boolean isParty() {
        return party;
    }

    /** 시작 층 (1 또는 체크포인트 4·9·14…). */
    public int getStartFloor() {
        return startFloor;
    }

    /** 모드 표시 이름 ("솔로" / "파티"). */
    public @NotNull String getModeLabel() {
        return modeLabel;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
