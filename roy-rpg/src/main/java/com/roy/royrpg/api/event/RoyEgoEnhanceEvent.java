package com.roy.royrpg.api.event;

import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * 0.10.0 화염 에고 무기 강화 이벤트 (RoyVisual 연동 계약 — 012-1_to뮤즈).
 *
 * <p>강화 모루에서 강화를 <b>시도할 때마다 1회</b> 발행됩니다(성공·실패 모두).
 * 실패 시 {@code afterLevel == beforeLevel}이며 단계는 내려가지 않습니다.</p>
 *
 * <ul>
 *   <li>{@code getPlayer()} — 강화한 플레이어</li>
 *   <li>{@code getEgoId()} — 에고 ID (예: {@code "flame_sword"})</li>
 *   <li>{@code getEgoUid()} — 아이템 고유 UUID</li>
 *   <li>{@code getBeforeLevel()} / {@code getAfterLevel()} — 강화 전/후 단계</li>
 *   <li>{@code isSuccess()} — 성공 여부</li>
 * </ul>
 */
public final class RoyEgoEnhanceEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final String egoId;
    private final UUID egoUid;
    private final int beforeLevel;
    private final int afterLevel;
    private final boolean success;

    public RoyEgoEnhanceEvent(Player player, String egoId, UUID egoUid,
                              int beforeLevel, int afterLevel, boolean success) {
        this.player = player;
        this.egoId = egoId == null ? "" : egoId;
        this.egoUid = egoUid;
        this.beforeLevel = beforeLevel;
        this.afterLevel = afterLevel;
        this.success = success;
    }

    public Player getPlayer() {
        return player;
    }

    public @NotNull String getEgoId() {
        return egoId;
    }

    public UUID getEgoUid() {
        return egoUid;
    }

    public int getBeforeLevel() {
        return beforeLevel;
    }

    public int getAfterLevel() {
        return afterLevel;
    }

    public boolean isSuccess() {
        return success;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
