package com.roy.royrpg.job;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

/** 보조직업 공통 도구·내구도·드롭 헬퍼. */
public final class JobSupport {
    private JobSupport() {
    }

    public static boolean isAxe(Material m) {
        return m != null && m.name().endsWith("_AXE");
    }

    public static boolean isPickaxe(Material m) {
        return m != null && m.name().endsWith("_PICKAXE");
    }

    public static boolean isShovel(Material m) {
        return m != null && m.name().endsWith("_SHOVEL");
    }

    public static boolean isFishingRod(Material m) {
        return m == Material.FISHING_ROD;
    }

    /** 0.4.0: 농부 도구 — 나무/돌/철/다이아몬드/네더라이트 괭이. */
    public static boolean isHoe(Material m) {
        return m != null && m.name().endsWith("_HOE");
    }

    /** 인벤토리에 해당 재료가 몇 개 있는지 (0.4.0 벌목꾼 자동 묘목 인벤 우선 판정). */
    public static int countItem(Player player, Material material) {
        if (player == null || material == null) {
            return 0;
        }
        int total = 0;
        ItemStack[] contents = player.getInventory().getStorageContents();
        if (contents == null) {
            return 0;
        }
        for (ItemStack stack : contents) {
            if (stack != null && stack.getType() == material) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    /**
     * 드롭 목록에서 지정 재료를 정확히 1개만 가로채 목록에서 제거합니다. (0.4.0 — 복사 0건)
     * 제거했으면 true, 해당 재료가 없으면 false.
     */
    public static boolean takeOneItem(java.util.List<ItemStack> drops, Material material) {
        if (drops == null || material == null) {
            return false;
        }
        for (int i = 0; i < drops.size(); i++) {
            ItemStack stack = drops.get(i);
            if (stack == null || stack.getType() != material || stack.getAmount() <= 0) {
                continue;
            }
            if (stack.getAmount() <= 1) {
                drops.remove(i);
            } else {
                stack.setAmount(stack.getAmount() - 1);
            }
            return true;
        }
        return false;
    }

    /** True when at least 1 durability point would remain after consuming {@code cost}. */
    public static boolean canConsume(ItemStack tool, int cost) {
        if (tool == null) {
            return false;
        }
        int max = tool.getType().getMaxDurability();
        if (max <= 0) {
            return true; // 손상 없는 도구(막대기 등)는 무제한 취급
        }
        ItemMeta meta = tool.getItemMeta();
        if (!(meta instanceof Damageable damageable)) {
            return false;
        }
        return damageable.getDamage() + cost < max - 1;
    }

    /**
     * 실제 캔 칸수만큼 내구도를 수동 소모합니다. 내구도 1에서 멈추며, 더 이상 소모할 수 없으면 false.
     * 도구를 든 플레이어의 주 손 슬롯에 변경을 반영합니다.
     */
    public static boolean consumeDurability(Player player, ItemStack tool, int cost) {
        if (tool == null) {
            return false;
        }
        int max = tool.getType().getMaxDurability();
        if (max <= 0) {
            return true;
        }
        ItemMeta meta = tool.getItemMeta();
        if (!(meta instanceof Damageable damageable)) {
            return false;
        }
        int newDamage = damageable.getDamage() + cost;
        if (newDamage >= max - 1) {
            // 내구도 1 남기고 중단
            damageable.setDamage(Math.max(damageable.getDamage(), max - 1));
            tool.setItemMeta(meta);
            player.getInventory().setItemInMainHand(tool);
            return false;
        }
        damageable.setDamage(newDamage);
        tool.setItemMeta(meta);
        player.getInventory().setItemInMainHand(tool);
        return true;
    }

    public static void dropAt(Block block, ItemStack... items) {
        World world = block.getWorld();
        Location at = block.getLocation().add(0.5, 0.5, 0.5);
        for (ItemStack item : items) {
            if (item != null && !item.getType().isAir()) {
                world.dropItemNaturally(at, item);
            }
        }
    }

    public static boolean consumeItemFromInventory(Player player, Material material, int amount) {
        if (material == null || amount <= 0) {
            return false;
        }
        int remaining = amount;
        org.bukkit.inventory.PlayerInventory inv = player.getInventory();
        for (int slot = 0; slot < inv.getSize(); slot++) {
            ItemStack stack = inv.getItem(slot);
            if (stack == null || stack.getType() != material) {
                continue;
            }
            int take = Math.min(remaining, stack.getAmount());
            stack.setAmount(stack.getAmount() - take);
            if (stack.getAmount() <= 0) {
                inv.setItem(slot, null);
            } else {
                inv.setItem(slot, stack);
            }
            remaining -= take;
            if (remaining <= 0) {
                return true;
            }
        }
        return false;
    }
}
