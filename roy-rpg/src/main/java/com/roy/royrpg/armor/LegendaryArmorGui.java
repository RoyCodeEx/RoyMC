package com.roy.royrpg.armor;

import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.ego.EgoItemFactory;
import com.roy.royrpg.mob.RoyMobHook;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * 0.15.0 🛡️ 전설 방어구 공방 GUI (/royrpg armor · 대장장이 NPC GUI 버튼) — 54칸.
 *
 * <pre>
 *  [4] 안내 (보유 파편·세트별 재료 수량 · 제작식)
 *  [9]  염화의 갑옷 정보   [11][12][13][14] 염화의 투구·흉갑·레깅스·부츠 제작
 *  [18] 거신의 갑옷 정보   [20][21][22][23] 거신의 투구·흉갑·레깅스·부츠 제작
 *  [27] 뇌신의 갑옷 정보   [29][30][31][32] 뇌신의 투구·흉갑·레깅스·부츠 제작
 *  [36] 설원의 갑옷 정보   [38][39][40][41] 설원의 투구·흉갑·레깅스·부츠 제작
 *  [53] 닫기
 * </pre>
 *
 * <p>제작식: 해당 부위 다이아몬드 방어구 1개(인챈트 100% 승계) + 에고 파편 4개 + 해당 보스 전용 재료 1개.
 * (파편·재료 수량은 config {@code armor.craft.fragment-cost} · {@code armor.craft.material-cost}.)</p>
 */
public final class LegendaryArmorGui implements Listener {
    public static final int SIZE = 54;
    public static final int SLOT_INFO = 4;
    public static final int SLOT_CLOSE = 53;
    /** 세트 행 시작 칸 (flame · earth · storm · frost). */
    public static final int[] SLOT_SET_HEADER = {9, 18, 27, 36};
    /** 세트별 제작 4칸 — 부위 순서 HELMET · CHESTPLATE · LEGGINGS · BOOTS. */
    public static final int[][] SLOT_CRAFT = {
            {11, 12, 13, 14},
            {20, 21, 22, 23},
            {29, 30, 31, 32},
            {38, 39, 40, 41},
    };

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;
    private static final String SEPARATOR = "<dark_gray>──────────────</dark_gray>";
    public static final String TITLE_PLAIN = "🛡️ 전설 방어구 공방";
    private static final String TITLE = "<gradient:#fbbf24:#f97316><bold>🛡️ 전설 방어구 공방</bold></gradient> <gray>· 전설 4세트</gray>";

    /** 공방 GUI 홀더. */
    public static final class ArmorHolder implements InventoryHolder {
        private Inventory inventory;

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return Objects.requireNonNull(inventory, "inventory");
        }
    }

    private final RoyRPGPlugin plugin;
    private final LegendaryArmorService service;

    public LegendaryArmorGui(RoyRPGPlugin plugin, LegendaryArmorService service) {
        this.plugin = plugin;
        this.service = service;
    }

    private RpgConfig cfg() {
        return plugin.rpgConfig();
    }

    private ArmorItemFactory items() {
        return service.items();
    }

    public void open(Player player) {
        if (player == null) {
            return;
        }
        player.openInventory(createInventory(player));
    }

    public Inventory createInventory(Player player) {
        ArmorHolder holder = new ArmorHolder();
        Inventory inventory = Bukkit.createInventory(holder, SIZE, Msg.parse(TITLE, Map.of()));
        holder.setInventory(inventory);
        fillInventory(player, inventory);
        return inventory;
    }

    /** 제작 칸 → 세트 (없으면 null). */
    public static LegendaryArmorSet setForSlot(int slot) {
        LegendaryArmorSet[] sets = LegendaryArmorSet.values();
        for (int r = 0; r < SLOT_CRAFT.length && r < sets.length; r++) {
            for (int s : SLOT_CRAFT[r]) {
                if (s == slot) {
                    return sets[r];
                }
            }
        }
        return null;
    }

    /** 제작 칸 → 부위 (없으면 null). */
    public static ArmorSlot armorSlotForSlot(int slot) {
        for (int r = 0; r < SLOT_CRAFT.length; r++) {
            for (int c = 0; c < SLOT_CRAFT[r].length; c++) {
                if (SLOT_CRAFT[r][c] == slot) {
                    return ArmorSlot.values()[c];
                }
            }
        }
        return null;
    }

    public void fillInventory(Player player, Inventory inventory) {
        if (inventory == null) {
            return;
        }
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        EgoItemFactory egoItems = plugin.egoService() == null ? null : plugin.egoService().items();
        int fragCost = cfg().armorCraftFragmentCost();
        int matCost = cfg().armorCraftMaterialCost();
        int fragments = egoItems == null || player == null ? 0 : egoItems.countItem(player, EgoItemFactory.ITEM_FRAGMENT);
        boolean enabled = service.enabled();
        boolean mob = RoyMobHook.available();

        List<String> infoLore = new ArrayList<>();
        infoLore.add("<gray>다이아 방어구에 보스 재료를 입혀 <white>전설 방어구 16종</white>을 만듭니다.</gray>");
        infoLore.add("<gray>같은 세트를 2 / 3 / 4부위 맞춰 입으면 세트 효과가 켜집니다.</gray>");
        infoLore.add(SEPARATOR);
        infoLore.add("<gray>제작식: 해당 부위 <white>다이아몬드 방어구 1개</white> <dark_gray>(인챈트 100% 승계)</dark_gray></gray>");
        infoLore.add("<gray>+ 에고 파편 <yellow>" + fragCost + "개</yellow> <dark_gray>(보유 " + fragments + "개)</dark_gray></gray>");
        infoLore.add("<gray>+ 해당 보스 전용 재료 <yellow>" + matCost + "개</yellow> <dark_gray>(보스 4종: 염화의 핵 · 거신의 심장 · 뇌신의 정수 · 빙결의 결정)</dark_gray></gray>");
        if (!mob && matCost > 0) {
            infoLore.add("<red>RoyMob 플러그인이 없어 보스 전용 재료를 얻을 수 없습니다.</red>");
        }
        if (!enabled) {
            infoLore.add("<red>전설 방어구 시스템이 config에서 비활성화되어 있습니다. (armor.enabled)</red>");
        } else {
            infoLore.add("<gold>[공방]</gold> <yellow>▶ 각 부위 아이콘을 클릭해 제작</yellow>");
        }
        inventory.setItem(SLOT_INFO, ItemUtil.create(Material.SMITHING_TABLE, 1,
                "<gradient:#fbbf24:#f97316><bold>🛡️ 전설 방어구 공방</bold></gradient>",
                infoLore, false, -1, false, Map.of()));

        LegendaryArmorSet[] sets = LegendaryArmorSet.values();
        for (int r = 0; r < sets.length && r < SLOT_CRAFT.length; r++) {
            LegendaryArmorSet set = sets[r];
            int haveMat = player == null || matCost <= 0 ? 0 : service.countBossMaterial(player, set.materialId());

            // 세트 정보 아이콘
            List<String> setLore = new ArrayList<>();
            setLore.add("<gray>" + set.displayName() + " · 짝 보스 <white>" + set.bossId() + "</white> · 재료 <white>" + set.materialName() + "</white></gray>");
            setLore.add("<gray>보유 " + set.materialName() + ": <yellow>" + haveMat + "</yellow></gray>");
            setLore.add(SEPARATOR);
            setLore.add("<gray>2세트: <aqua>" + set.twoSetBonus() + "</aqua></gray>");
            setLore.add("<gray>3세트: <aqua>" + set.threeSetBonus() + "</aqua></gray>");
            setLore.add("<gold>4세트: <yellow>" + set.fourSetBonus() + "</yellow></gold>");
            setLore.add("<gray>4세트 풀셋: <white>전용 오라 파티클</white></gray>");
            setLore.add("<gray>짝꿍 에고 무기: <white>" + items().linkedEgoPlainName(set) + "</white></gray>");
            ItemStack header = ItemUtil.create(setCrownMaterial(set), 1, set.displayNameMini(), setLore, false, -1, false, Map.of());
            applyItemModel(header, "roymc:" + set.id() + "_helmet");
            inventory.setItem(SLOT_SET_HEADER[r], header);

            // 부위별 제작 버튼
            ArmorSlot[] slots = ArmorSlot.values();
            for (int c = 0; c < slots.length && c < SLOT_CRAFT[r].length; c++) {
                ArmorSlot slot = slots[c];
                boolean hasDiamond = service.findDiamondArmorSlot(player, slot) >= 0;
                boolean canFrag = fragments >= fragCost;
                boolean canMat = matCost <= 0 || haveMat >= matCost;
                boolean canCraft = enabled && hasDiamond && canFrag && canMat;
                String pieceName = ArmorItemFactory.piecePlainName(set, slot);
                List<String> lore = new ArrayList<>();
                lore.add("<gray>방어력 <white>+" + EgoItemFactory.trimNumber(slot.defense()) + "</white> · 강인함 <white>+"
                        + EgoItemFactory.trimNumber(slot.toughness()) + "</white> <dark_gray>(네더라이트와 동일)</dark_gray></gray>");
                lore.add(SEPARATOR);
                lore.add((hasDiamond ? "<green>✔</green>" : "<red>✘</red>") + " <gray>다이아몬드 " + slot.label() + " <white>1개</white></gray>");
                lore.add((canFrag ? "<green>✔</green>" : "<red>✘</red>") + " <gray>에고 파편 <white>" + fragCost + "개</white> <dark_gray>(보유 "
                        + fragments + "개)</dark_gray></gray>");
                if (matCost > 0) {
                    lore.add((canMat ? "<green>✔</green>" : "<red>✘</red>") + " <gray>" + set.materialName() + " <white>" + matCost
                            + "개</white> <dark_gray>(보유 " + haveMat + "개)</dark_gray></gray>");
                }
                lore.add("<gray>다이아 방어구의 <white>인챈트 100% 승계</white></gray>");
                if (!enabled) {
                    lore.add("<red>비활성화되어 있습니다. (armor.enabled)</red>");
                } else if (canCraft) {
                    lore.add("<gold>[제작]</gold> <yellow>▶ 클릭: " + pieceName + " 제작</yellow>");
                } else {
                    lore.add("<red>재료가 부족합니다.</red>");
                }
                ItemStack icon = ItemUtil.create(slot.material(), 1,
                        ArmorItemFactory.pieceDisplayName(set, slot), lore, canCraft, -1, false, Map.of());
                applyItemModel(icon, ArmorItemFactory.itemModelKey(set, slot));
                inventory.setItem(SLOT_CRAFT[r][c], icon);
            }
        }

        inventory.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<gray>닫기</gray>",
                List.of("<dark_gray>전설 방어구 공방을 닫습니다.</dark_gray>"), false, -1, false, Map.of()));
    }

    private static Material setCrownMaterial(LegendaryArmorSet set) {
        return switch (set) {
            case FLAME -> Material.BLAZE_POWDER;
            case EARTH -> Material.HEART_OF_THE_SEA;
            case STORM -> Material.LIGHTNING_ROD;
            case FROST -> Material.SNOWBALL;
        };
    }

    private static void applyItemModel(ItemStack stack, String modelKey) {
        if (stack == null || modelKey == null || modelKey.isBlank()) {
            return;
        }
        NamespacedKey key = NamespacedKey.fromString(modelKey.trim());
        ItemMeta meta = stack.getItemMeta();
        if (key != null && meta != null) {
            meta.setItemModel(key);
            stack.setItemMeta(meta);
        }
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof ArmorHolder)) {
            return;
        }
        event.setCancelled(true);
        if (event.getWhoClicked() instanceof Player player) {
            handleClick(player, top, event.getRawSlot());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ArmorHolder) {
            event.setCancelled(true);
        }
    }

    /** 슬롯 클릭 처리 (자동 검증에서 직접 호출 가능). */
    public boolean handleClick(Player player, Inventory inventory, int slot) {
        if (player == null || inventory == null) {
            return false;
        }
        if (slot == SLOT_CLOSE) {
            player.closeInventory();
            return true;
        }
        LegendaryArmorSet set = setForSlot(slot);
        ArmorSlot armorSlot = armorSlotForSlot(slot);
        if (set != null && armorSlot != null) {
            LegendaryArmorService.CraftOutcome outcome = service.craft(player, set, armorSlot);
            fillInventory(player, inventory);
            return outcome.ok();
        }
        return false;
    }
}
