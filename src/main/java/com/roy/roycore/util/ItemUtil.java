package com.roy.roycore.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

/** Shared helper for building configured ItemStacks with MiniMessage names/lore. */
public final class ItemUtil {
    private ItemUtil() {
    }

    public static ItemStack create(
            Material material,
            int amount,
            String displayName,
            List<String> lore,
            boolean glow,
            int customModelData,
            boolean unbreakable,
            Map<String, String> placeholders
    ) {
        Material safeMaterial = material == null || material.isAir() ? Material.STONE : material;
        ItemStack item = new ItemStack(safeMaterial, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        if (displayName != null && !displayName.isBlank()) {
            meta.displayName(Text.parse(displayName, placeholders));
        }
        if (lore != null && !lore.isEmpty()) {
            List<Component> lines = new ArrayList<>();
            for (String line : lore) {
                if (line != null) {
                    lines.add(Text.parse(line, placeholders));
                }
            }
            meta.lore(lines);
        }
        if (glow) {
            meta.setEnchantmentGlintOverride(Boolean.TRUE);
        }
        if (customModelData > 0) {
            // Paper 26.x: legacy 정수 CustomModelData 대신 컴포넌트 floats로 설정합니다.
            CustomModelDataComponent component = meta.getCustomModelDataComponent();
            component.setFloats(List.of((float) customModelData));
            meta.setCustomModelDataComponent(component);
        }
        if (unbreakable) {
            meta.setUnbreakable(true);
        }
        item.setItemMeta(meta);
        return item;
    }

    /** Splits a prototype stack according to its material's max stack size. */
    public static List<ItemStack> splitStack(ItemStack prototype) {
        if (prototype == null || prototype.getType().isAir() || prototype.getAmount() <= 0) {
            return List.of();
        }
        int max = Math.max(1, prototype.getType().getMaxStackSize());
        return splitStack(prototype, prototype.getAmount(), max);
    }

    public static List<ItemStack> splitStack(ItemStack prototype, int total, int maxPerStack) {
        List<ItemStack> result = new ArrayList<>();
        if (prototype == null || prototype.getType().isAir() || total <= 0) {
            return result;
        }
        int limit = Math.max(1, Math.min(64, maxPerStack));
        int remaining = total;
        while (remaining > 0) {
            int amount = Math.min(limit, remaining);
            ItemStack copy = prototype.clone();
            copy.setAmount(amount);
            result.add(copy);
            remaining -= amount;
        }
        return result;
    }

    public static int readInt(Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public static long readLong(Object value, long fallback) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public static boolean readBoolean(Object value, boolean fallback) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof String text) {
            return Boolean.parseBoolean(text.trim());
        }
        return fallback;
    }

    public static List<String> readStringList(Object value) {
        List<String> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object entry : list) {
                if (entry != null) {
                    result.add(String.valueOf(entry));
                }
            }
        }
        return result;
    }

    public static String readString(Object value, String fallback) {
        if (value == null) {
            return fallback;
        }
        return String.valueOf(value);
    }
}
