package com.roy.royrpg.ego;

import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.util.Msg;
import java.util.List;
import java.util.Objects;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * 0.10.0 Haven 대장장이 NPC GUI (27칸).
 *
 * <ul>
 *   <li>[⚔ 화염 에고 검 제작] — 재료 5개 → 에고 검 1자루 (미귀속)</li>
 *   <li>[✦ 각성석 교환] — 각성석 파편 5개 → 각성석 1개</li>
 * </ul>
 */
public final class EgoNpcGui implements Listener {
    public static final int SIZE = 27;
    public static final int SLOT_INFO = 4;
    public static final int SLOT_CRAFT = 11;
    public static final int SLOT_EXCHANGE = 15;
    public static final int SLOT_CLOSE = 22;

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;
    private static final String TITLE = "<gold><bold>⚒ 대장장이</bold></gold> <gray>· 화염 에고 무기</gray>";

    /** 대장장이 GUI 홀더. */
    public static final class CraftHolder implements InventoryHolder {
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
    private final EgoService ego;

    public EgoNpcGui(RoyRPGPlugin plugin, EgoService ego) {
        this.plugin = plugin;
        this.ego = ego;
    }

    private RpgConfig cfg() {
        return plugin.rpgConfig();
    }

    public void open(Player player) {
        if (player == null) {
            return;
        }
        player.openInventory(createInventory(player));
    }

    public Inventory createInventory(Player player) {
        CraftHolder holder = new CraftHolder();
        Inventory inventory = Bukkit.createInventory(holder, SIZE, Msg.parse(TITLE, java.util.Map.of()));
        holder.setInventory(inventory);
        fillInventory(player, inventory);
        return inventory;
    }

    /** 내용을 다시 채웁니다 (제작·교환 후 보유 수량 갱신). */
    public void fillInventory(Player player, Inventory inventory) {
        if (inventory == null) {
            return;
        }
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, java.util.Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        EgoItemFactory items = ego.items();
        int craftCost = cfg().egoSwordMaterialCost();
        int exchangeCost = cfg().egoStoneFragmentCost();
        int materials = items.countItem(player, EgoItemFactory.ITEM_MATERIAL);
        int fragments = items.countItem(player, EgoItemFactory.ITEM_FRAGMENT);
        int stones = items.countItem(player, EgoItemFactory.ITEM_STONE);

        inventory.setItem(SLOT_INFO, ItemUtil.create(Material.BLAZE_POWDER, 1,
                "<gold><bold>⚒ 대장장이</bold></gold>",
                List.of("<gray>화염 에고 무기의 재료로 <white>에고 검</white>을 만들고</gray>",
                        "<gray>파편을 모아 <white>각성석</white>으로 바꿔 줍니다.</gray>",
                        "<dark_gray>──────────────</dark_gray>",
                        "<gray>보유 재료: <yellow>" + materials + "개</yellow></gray>",
                        "<gray>보유 파편: <light_purple>" + fragments + "개</light_purple></gray>",
                        "<gray>보유 각성석: <gold>" + stones + "개</gold></gray>"),
                true, -1, false, java.util.Map.of()));

        boolean canCraft = materials >= craftCost;
        inventory.setItem(SLOT_CRAFT, ItemUtil.create(Material.NETHERITE_SWORD, 1,
                "<gold><bold>⚔ 화염 에고 검 제작</bold></gold>",
                List.of("<gray>재료 <yellow>" + craftCost + "개</yellow> → <white>화염 에고 검 1자루</white></gray>",
                        "<gray>제작한 검은 <white>미귀속</white> 상태입니다.</gray>",
                        "<gray>처음 사용하는 플레이어에게 귀속됩니다.</gray>",
                        "<gray>보유 재료: <yellow>" + materials + " / " + craftCost + "</yellow></gray>",
                        canCraft ? "<yellow>▶ 클릭해서 제작</yellow>"
                                : "<red>재료가 부족합니다.</red>"),
                canCraft, -1, false, java.util.Map.of()));

        boolean canExchange = fragments >= exchangeCost;
        inventory.setItem(SLOT_EXCHANGE, ItemUtil.create(Material.NETHER_STAR, 1,
                "<aqua><bold>✦ 각성석 교환</bold></aqua>",
                List.of("<gray>각성석 파편 <light_purple>" + exchangeCost + "개</light_purple> → <gold>각성석 1개</gold></gray>",
                        "<gray>각성석은 강화 모루에서 에고 검 강화에 사용합니다.</gray>",
                        "<gray>보유 파편: <light_purple>" + fragments + " / " + exchangeCost + "</light_purple></gray>",
                        canExchange ? "<yellow>▶ 클릭해서 교환</yellow>"
                                : "<red>파편이 부족합니다.</red>"),
                canExchange, -1, false, java.util.Map.of()));

        inventory.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<gray>닫기</gray>",
                List.of("<dark_gray>대장장이 창을 닫습니다.</dark_gray>"), false, -1, false, java.util.Map.of()));
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof CraftHolder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        handleClick(player, top, event.getRawSlot());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof CraftHolder) {
            event.setCancelled(true);
        }
    }

    /** 슬롯 클릭 처리 (자동 검증에서 직접 호출 가능). */
    public boolean handleClick(Player player, Inventory inventory, int slot) {
        if (player == null) {
            return false;
        }
        if (slot == SLOT_CRAFT) {
            boolean ok = ego.craftSword(player);
            fillInventory(player, inventory);
            return ok;
        }
        if (slot == SLOT_EXCHANGE) {
            boolean ok = ego.exchangeStone(player);
            fillInventory(player, inventory);
            return ok;
        }
        if (slot == SLOT_CLOSE) {
            player.closeInventory();
            return true;
        }
        return false;
    }
}
