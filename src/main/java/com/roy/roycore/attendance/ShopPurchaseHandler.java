package com.roy.roycore.attendance;

import org.bukkit.entity.Player;

/**
 * Extension hook for attendance shop rewards. RoyRPG / RoyVisual can register
 * custom actions such as {@code royrpg:skill_book} via
 * {@link AttendanceShop#registerHandler(String, ShopPurchaseHandler)}.
 *
 * <p>The shop deducts coins first and refunds them when this returns false.</p>
 */
@FunctionalInterface
public interface ShopPurchaseHandler {
    boolean deliver(Player player, ShopItem item);
}
