package com.roy.royrpg.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * 0.10.0 화염 에고 무기 사용 차단 이벤트 (RoyVisual 연동 계약 — 012-1_to뮤즈).
 *
 * <p>에고 무기를 사용할 수 없어 공격/스킬/강화가 차단될 때 발행됩니다.
 * 같은 플레이어·사유에 대해서는 {@code ego.denied-message-cooldown-ms} 쿨타임을 걸어 과발행을 막습니다.</p>
 *
 * <ul>
 *   <li>{@code getPlayer()} — 시도한 플레이어</li>
 *   <li>{@code getEgoId()} — 에고 ID (예: {@code "flame_sword"})</li>
 *   <li>{@code getReason()} — {@code "LEVEL_LOW"} (검 숙련도 부족) / {@code "NOT_OWNER"} (타인 귀속)</li>
 * </ul>
 */
public final class RoyEgoEquipDeniedEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    public static final String REASON_LEVEL_LOW = "LEVEL_LOW";
    public static final String REASON_NOT_OWNER = "NOT_OWNER";

    private final Player player;
    private final String egoId;
    private final String reason;

    public RoyEgoEquipDeniedEvent(Player player, String egoId, String reason) {
        this.player = player;
        this.egoId = egoId == null ? "" : egoId;
        this.reason = reason == null ? "" : reason;
    }

    public Player getPlayer() {
        return player;
    }

    public @NotNull String getEgoId() {
        return egoId;
    }

    public @NotNull String getReason() {
        return reason;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
