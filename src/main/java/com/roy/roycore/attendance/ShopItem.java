package com.roy.roycore.attendance;

import java.util.List;
import org.bukkit.Material;

/** Config-driven attendance shop entry. */
public record ShopItem(
        String id,
        int slot,
        long cost,
        String action,
        Material material,
        int rewardAmount,
        String displayName,
        List<String> guiLore,
        List<String> rewardLore,
        boolean glow,
        int customModelData,
        String command
) {
    public ShopItem {
        guiLore = guiLore == null ? List.of() : List.copyOf(guiLore);
        rewardLore = rewardLore == null ? List.of() : List.copyOf(rewardLore);
    }
}
