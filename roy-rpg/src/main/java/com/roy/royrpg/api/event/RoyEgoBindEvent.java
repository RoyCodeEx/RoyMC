package com.roy.royrpg.api.event;

import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * 0.10.0 화염 에고 무기 귀속 이벤트 (RoyVisual 연동 계약 — 012-1_to뮤즈).
 *
 * <p>미귀속 에고 무기를 플레이어가 처음 사용/공격/스킬/강화 시도할 때
 * {@code owner_uuid}가 그 플레이어로 고정되며 <b>정확히 1회</b> 발행됩니다.</p>
 *
 * <ul>
 *   <li>{@code getPlayer()} — 귀속된 플레이어</li>
 *   <li>{@code getEgoId()} — 에고 ID (예: {@code "flame_sword"})</li>
 *   <li>{@code getEgoUid()} — 아이템 고유 UUID ({@code roymc:ego_uid})</li>
 *   <li>{@code getLevel()} — 현재 강화 단계 (0~5)</li>
 * </ul>
 */
public final class RoyEgoBindEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final String egoId;
    private final UUID egoUid;
    private final int level;

    public RoyEgoBindEvent(Player player, String egoId, UUID egoUid, int level) {
        this.player = player;
        this.egoId = egoId == null ? "" : egoId;
        this.egoUid = egoUid;
        this.level = level;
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

    public int getLevel() {
        return level;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
