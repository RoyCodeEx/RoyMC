package com.roy.royrpg.tower;

import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * 0.9.0 무한의 탑 전용 아이템 2종과 탑 몹 표식.
 *
 * <ul>
 *   <li><b>무한의 탑 입장권</b> ({@link Material#PAPER}) — PDC {@code roymc:tower_ticket} = "1".
 *       일반 종이와 완전히 분리되어 이 PDC 태그가 붙은 아이템만 입장권으로 인정합니다.</li>
 *   <li><b>무한의 탑 부활 티켓</b> ({@link Material#TOTEM_OF_UNDYING}) — PDC {@code roymc:tower_revive_ticket} = "1".
 *       일반 불사의 토템과 완전히 분리됩니다.</li>
 *   <li>탑 몹 표식 {@code roymc:tower_mob} = sessionId — 세션 종료·서버 재시작 시 잔여 몹 정리에 사용합니다.</li>
 * </ul>
 *
 * <p>획득처: 출석 상점(RoyCore 1.5.0 — 입장권 슬롯 12 · 30코인 / 부활 티켓 슬롯 14 · 20코인 · action
 * {@code royrpg:tower_ticket} · {@code royrpg:tower_revive_ticket}) · 보스 층 부활 티켓 랜덤 드롭 ·
 * 관리자 명령 {@code /royrpg tower give}.</p>
 */
public final class TowerItemFactory {
    /** PDC 키: 무한의 탑 입장권 서명 (roymc:tower_ticket). */
    public static final NamespacedKey PDC_TOWER_TICKET = new NamespacedKey("roymc", "tower_ticket");
    /** PDC 키: 무한의 탑 부활 티켓 서명 (roymc:tower_revive_ticket). */
    public static final NamespacedKey PDC_TOWER_REVIVE_TICKET = new NamespacedKey("roymc", "tower_revive_ticket");
    /** PDC 키: 탑 세션 몹 표식 (roymc:tower_mob = sessionId). */
    public static final NamespacedKey PDC_TOWER_MOB = new NamespacedKey("roymc", "tower_mob");

    public static final Material TICKET_MATERIAL = Material.PAPER;
    public static final Material REVIVE_MATERIAL = Material.TOTEM_OF_UNDYING;

    public static final String TICKET_NAME = "<gradient:#f59e0b:#ef4444><bold>무한의 탑 입장권</bold></gradient>";
    public static final List<String> TICKET_LORE = List.of(
            "<gray>로비 탑 독서대에서 무한의 탑에 도전합니다.</gray>",
            "<gray>입장할 때 1장이 소모됩니다. (파티는 전원 각 1장)</gray>",
            "<dark_gray>PDC 서명이 붙은 RoyRPG 전용 아이템</dark_gray>");

    public static final String REVIVE_NAME = "<gradient:#22c55e:#a3e635><bold>무한의 탑 부활 티켓</bold></gradient>";
    public static final List<String> REVIVE_LORE = List.of(
            "<gray>탑 쉼터 독서대에서 사망한 파티원을 부활시킵니다.</gray>",
            "<gray>부활 1명당 1장이 소모됩니다.</gray>",
            "<dark_gray>PDC 서명이 붙은 RoyRPG 전용 아이템</dark_gray>");

    private TowerItemFactory() {
    }

    // ------------------------------------------------------------------
    // 생성
    // ------------------------------------------------------------------

    /** 무한의 탑 입장권 1장. */
    public static ItemStack createTicketOne() {
        return sign(ItemUtil.create(TICKET_MATERIAL, 1, TICKET_NAME, TICKET_LORE, true, -1, false, Map.of()),
                PDC_TOWER_TICKET);
    }

    /** 무한의 탑 입장권 {@code amount}장을 스택 크기에 맞춰 나눠 만듭니다. */
    public static List<ItemStack> createTicketStacks(int amount) {
        if (amount <= 0) {
            return List.of();
        }
        return ItemUtil.splitStack(createTicketOne(), amount, Math.max(1, TICKET_MATERIAL.getMaxStackSize()));
    }

    /** 무한의 탑 부활 티켓 1장. */
    public static ItemStack createReviveOne() {
        return sign(ItemUtil.create(REVIVE_MATERIAL, 1, REVIVE_NAME, REVIVE_LORE, true, -1, false, Map.of()),
                PDC_TOWER_REVIVE_TICKET);
    }

    /** 무한의 탑 부활 티켓 {@code amount}장을 스택 크기에 맞춰 나눠 만듭니다. */
    public static List<ItemStack> createReviveStacks(int amount) {
        if (amount <= 0) {
            return List.of();
        }
        return ItemUtil.splitStack(createReviveOne(), amount, Math.max(1, REVIVE_MATERIAL.getMaxStackSize()));
    }

    private static ItemStack sign(ItemStack item, NamespacedKey key) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, "1");
            item.setItemMeta(meta);
        }
        return item;
    }

    // ------------------------------------------------------------------
    // 판별 (PDC 분리 — 일반 종이/토템은 절대 통과하지 않음)
    // ------------------------------------------------------------------

    public static boolean isTowerTicket(ItemStack item) {
        return hasKey(item, PDC_TOWER_TICKET);
    }

    public static boolean isReviveTicket(ItemStack item) {
        return hasKey(item, PDC_TOWER_REVIVE_TICKET);
    }

    private static boolean hasKey(ItemStack item, NamespacedKey key) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        try {
            return meta.getPersistentDataContainer().has(key, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // 개수 세기 / 소모 / 지급
    // ------------------------------------------------------------------

    /** 인벤토리(보관 36칸 + 핫바 + 보조손)에 있는 무한의 탑 입장권 개수. */
    public static int countTickets(Player player) {
        return count(player, true);
    }

    /** 인벤토리(보관 36칸 + 핫바 + 보조손)에 있는 무한의 탑 부활 티켓 개수. */
    public static int countReviveTickets(Player player) {
        return count(player, false);
    }

    private static int count(Player player, boolean ticket) {
        if (player == null) {
            return 0;
        }
        int count = 0;
        try {
            ItemStack[] contents = player.getInventory().getStorageContents();
            if (contents != null) {
                for (ItemStack item : contents) {
                    if (matches(item, ticket)) {
                        count += Math.max(1, item.getAmount());
                    }
                }
            }
            ItemStack off = player.getInventory().getItemInOffHand();
            if (matches(off, ticket)) {
                count += Math.max(1, off.getAmount());
            }
        } catch (RuntimeException ex) {
            return count;
        }
        return count;
    }

    private static boolean matches(ItemStack item, boolean ticket) {
        return ticket ? isTowerTicket(item) : isReviveTicket(item);
    }

    /**
     * 지정한 종류의 티켓 1장을 인벤토리에서 소모합니다. (크리에이티브 모드 예외)
     *
     * @return 실제로 1장을 소모했으면 true (크리에이티브라면 소모 없이 true)
     */
    public static boolean consumeOne(Player player, boolean ticket) {
        if (player == null) {
            return false;
        }
        if (player.getGameMode() == GameMode.CREATIVE) {
            return count(player, ticket) > 0;
        }
        try {
            ItemStack[] contents = player.getInventory().getStorageContents();
            if (contents != null) {
                for (int i = 0; i < contents.length; i++) {
                    ItemStack item = contents[i];
                    if (!matches(item, ticket)) {
                        continue;
                    }
                    if (item.getAmount() <= 1) {
                        contents[i] = null;
                        // getStorageContents()는 복사본일 수 있으므로 인벤토리 슬롯에 직접 반영합니다.
                        player.getInventory().setItem(i, null);
                    } else {
                        item.setAmount(item.getAmount() - 1);
                        player.getInventory().setItem(i, item);
                    }
                    return true;
                }
            }
            ItemStack off = player.getInventory().getItemInOffHand();
            if (matches(off, ticket)) {
                if (off.getAmount() <= 1) {
                    player.getInventory().setItemInOffHand(null);
                } else {
                    off.setAmount(off.getAmount() - 1);
                    player.getInventory().setItemInOffHand(off);
                }
                return true;
            }
        } catch (RuntimeException ex) {
            return false;
        }
        return false;
    }

    /**
     * 티켓을 {@code amount}장 지급합니다. 인벤토리가 가득 차 못 넣은 개수는 발밑에 떨어뜨립니다.
     *
     * @return 발밑에 떨어뜨린 개수 (0이면 전부 인벤토리에 들어감)
     */
    public static int give(RoyRPGPlugin plugin, Player player, int amount, boolean ticket) {
        if (player == null || amount <= 0) {
            return 0;
        }
        List<ItemStack> stacks = new ArrayList<>(ticket ? createTicketStacks(amount) : createReviveStacks(amount));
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
                        plugin.getLogger().warning("탑 티켓 발밑 드롭 실패: " + ex.getMessage());
                    }
                }
            }
        }
        return dropped;
    }

    // ------------------------------------------------------------------
    // 탑 몹 표식
    // ------------------------------------------------------------------

    public static String readTowerMobTag(org.bukkit.entity.Entity entity) {
        if (entity == null) {
            return null;
        }
        try {
            return entity.getPersistentDataContainer().get(PDC_TOWER_MOB, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    public static boolean isTowerMob(org.bukkit.entity.Entity entity) {
        return readTowerMobTag(entity) != null;
    }
}
