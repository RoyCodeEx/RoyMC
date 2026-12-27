package com.roy.royrpg.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * 0.9.0 무한의 탑 <b>쉼터 부활</b> 이벤트 (RoyVisual 연동 계약 — 011_to뮤즈).
 *
 * <p>쉼터(REST) 층에서 생존자가 부활 티켓 1장을 사용해 사망한 파티원 1명을 부활시킬 때
 * <b>정확히 1회</b> 발행됩니다.</p>
 */
public final class RoyTowerReviveEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player reviver;
    private final Player target;
    private final int floor;

    public RoyTowerReviveEvent(Player reviver, Player target, int floor) {
        this.reviver = reviver;
        this.target = target;
        this.floor = floor;
    }

    /** 부활 티켓을 사용한 생존자. */
    public @NotNull Player getReviver() {
        return reviver;
    }

    /** 부활한 파티원. */
    public @NotNull Player getTarget() {
        return target;
    }

    /** 부활이 이루어진 쉼터 층 (4·9·14…). */
    public int getFloor() {
        return floor;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
