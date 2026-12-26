package com.roy.roycore.attendance;

import java.util.List;
import org.bukkit.inventory.ItemStack;

/** Reward granted when a consecutive attendance streak hits the configured day count. */
public record MilestoneReward(int day, long bonusCoins, List<ItemStack> bonusItems, String message) {
    public MilestoneReward {
        bonusItems = bonusItems == null ? List.of() : List.copyOf(bonusItems);
        message = message == null ? "" : message;
    }
}
