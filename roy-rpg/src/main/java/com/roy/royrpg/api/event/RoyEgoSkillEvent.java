package com.roy.royrpg.api.event;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * 0.10.0 화염 에고 무기 스킬 발동 이벤트 (RoyVisual 연동 계약 — 012-1_to뮤즈).
 *
 * <p>에고 스킬이 <b>발동할 때마다 1회</b> 발행됩니다. 화염 휠윈드는 시작 시 1회만 발행하며
 * 회전 틱 연출은 {@code level}·{@code origin} 기준으로 RoyVisual이 처리합니다.</p>
 *
 * <ul>
 *   <li>{@code getPlayer()} — 시전자</li>
 *   <li>{@code getEgoId()} — 에고 ID (예: {@code "flame_sword"})</li>
 *   <li>{@code getSkillKey()} — {@code "flame_path"} / {@code "flame_whirlwind"}</li>
 *   <li>{@code getLevel()} — 현재 강화 단계 (0~5)</li>
 *   <li>{@code getOrigin()} — 발동 위치 (복사본)</li>
 * </ul>
 */
public final class RoyEgoSkillEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final String egoId;
    private final String skillKey;
    private final int level;
    private final Location origin;

    public RoyEgoSkillEvent(Player player, String egoId, String skillKey, int level, Location origin) {
        this.player = player;
        this.egoId = egoId == null ? "" : egoId;
        this.skillKey = skillKey == null ? "" : skillKey;
        this.level = level;
        this.origin = origin == null ? null : origin.clone();
    }

    public Player getPlayer() {
        return player;
    }

    public @NotNull String getEgoId() {
        return egoId;
    }

    public @NotNull String getSkillKey() {
        return skillKey;
    }

    public int getLevel() {
        return level;
    }

    public Location getOrigin() {
        return origin == null ? null : origin.clone();
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
