package com.roy.roycore.tower;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * 1.5.0: 플레이어가 <b>등록된 무한의 탑 게시판 독서대</b>를 우클릭했을 때 RoyCore가 발행하는 이벤트.
 *
 * <p>마을 게시판({@code TownBoardInteractEvent})과 분리된 이벤트입니다. RoyCore는 이 이벤트를 발행하면서
 * 독서대 기본 우클릭(책 열기)을 취소합니다. RoyRPG 등 다른 플러그인은 이 이벤트를 받아 탑 입장 GUI를 엽니다.
 * 등록되지 않은 일반 독서대에서는 이 이벤트가 발행되지 않습니다.</p>
 */
public final class TowerBoardInteractEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final Block block;
    private boolean cancelled;

    public TowerBoardInteractEvent(@NotNull Player player, @NotNull Block block) {
        this.player = player;
        this.block = block;
    }

    public @NotNull Player getPlayer() {
        return player;
    }

    public @NotNull Block getBlock() {
        return block;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
