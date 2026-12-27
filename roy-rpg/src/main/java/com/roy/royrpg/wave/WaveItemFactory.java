package com.roy.royrpg.wave;

import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * 0.8.0 Frontier Wave 소환 아이템 — <b>도전장의 뿔피리</b> ({@link Material#GOAT_HORN}).
 *
 * <ul>
 *   <li>PDC 서명: {@code roymc:wave_summon_item} = {@code "1"} — 이 태그가 붙은 아이템만 Wave를 소환합니다.</li>
 *   <li>Wave 몹 표식: {@code roymc:wave_mob} = waveId 문자열 — 세션 종료·서버 재시작 시 잔여 몹 정리에 사용합니다.</li>
 *   <li>획득처 3가지: 출석 상점(50코인 · action {@code royrpg:wave_horn}) · 정예/보스 드롭 · 일일 퀘스트 WAVE_CLEAR 1개 자동 지급.</li>
 * </ul>
 */
public final class WaveItemFactory {
    /** PDC 키: Wave 소환 아이템 서명 (roymc:wave_summon_item). */
    public static final NamespacedKey PDC_WAVE_SUMMON_ITEM = new NamespacedKey("roymc", "wave_summon_item");
    /** PDC 키: Wave 세션 몹 표식 (roymc:wave_mob = waveId). */
    public static final NamespacedKey PDC_WAVE_MOB = new NamespacedKey("roymc", "wave_mob");

    public static final Material MATERIAL = Material.GOAT_HORN;
    public static final String DISPLAY_NAME = "<gradient:#38bdf8:#818cf8><bold>도전장의 뿔피리</bold></gradient>";
    public static final List<String> LORE = List.of(
            "<gray>Frontier 필드에서 우클릭하면 웨이브가 몰려옵니다.</gray>",
            "<gray>마을 보호 구역 밖에서만 사용할 수 있습니다.</gray>",
            "<dark_gray>사용하면 1개가 소모됩니다. (크리에이티브 모드 제외)</dark_gray>",
            "<dark_gray>PDC 서명이 붙은 RoyRPG 전용 아이템</dark_gray>");

    private WaveItemFactory() {
    }

    /** 도전장의 뿔피리 1개(단품 스택). */
    public static ItemStack createOne() {
        ItemStack item = ItemUtil.create(MATERIAL, 1, DISPLAY_NAME, LORE, true, -1, false, Map.of());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(PDC_WAVE_SUMMON_ITEM, PersistentDataType.STRING, "1");
            item.setItemMeta(meta);
        }
        return item;
    }

    /** 도전장의 뿔피리 {@code amount}개를 최대 스택 크기(GOAT_HORN = 1개)로 나눠 만듭니다. */
    public static List<ItemStack> createStacks(int amount) {
        if (amount <= 0) {
            return List.of();
        }
        ItemStack prototype = createOne();
        return ItemUtil.splitStack(prototype, amount, Math.max(1, MATERIAL.getMaxStackSize()));
    }

    /** PDC 서명 {@code roymc:wave_summon_item}이 붙은 아이템인지. */
    public static boolean isWaveHorn(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        try {
            return meta.getPersistentDataContainer().has(PDC_WAVE_SUMMON_ITEM, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 인벤토리(보관 + 보조손)에 있는 도전장의 뿔피리 개수. */
    public static int countHorns(Player player) {
        if (player == null) {
            return 0;
        }
        int count = 0;
        try {
            ItemStack[] contents = player.getInventory().getStorageContents();
            if (contents != null) {
                for (ItemStack item : contents) {
                    if (isWaveHorn(item)) {
                        count += Math.max(1, item.getAmount());
                    }
                }
            }
            ItemStack off = player.getInventory().getItemInOffHand();
            if (isWaveHorn(off)) {
                count += Math.max(1, off.getAmount());
            }
        } catch (RuntimeException ex) {
            return count;
        }
        return count;
    }

    /**
     * 도전장의 뿔피리를 {@code amount}개 지급합니다. 인벤토리가 가득 차 못 넣은 개수는 플레이어 발밑에 떨어뜨립니다.
     *
     * @return 발밑에 떨어뜨린 개수 (0이면 전부 인벤토리에 들어감)
     */
    public static int give(RoyRPGPlugin plugin, Player player, int amount) {
        if (player == null || amount <= 0) {
            return 0;
        }
        List<ItemStack> stacks = new ArrayList<>(createStacks(amount));
        if (stacks.isEmpty()) {
            return 0;
        }
        int dropped = 0;
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(stacks.toArray(new ItemStack[0]));
        if (leftover != null && !leftover.isEmpty()) {
            Location at = player.getLocation();
            for (ItemStack item : leftover.values()) {
                if (item == null || item.getType().isAir()) {
                    continue;
                }
                dropped += Math.max(1, item.getAmount());
                try {
                    if (at != null && at.getWorld() != null) {
                        at.getWorld().dropItemNaturally(at, item);
                    }
                } catch (RuntimeException ex) {
                    if (plugin != null) {
                        plugin.getLogger().warning("도전장의 뿔피리 발밑 드롭 실패: " + ex.getMessage());
                    }
                }
            }
        }
        return dropped;
    }
}
