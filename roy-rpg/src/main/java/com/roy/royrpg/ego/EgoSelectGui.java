package com.roy.royrpg.ego;

import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * 0.14.0 에고 무기 선택 교환권 GUI.
 *
 * <ul>
 *   <li>교환권(PDC {@code roymc:ego_item_type = select_ticket})을 우클릭하면 열립니다.</li>
 *   <li>config에서 활성화된 에고 무기 5종을 {@link EgoWeapon#values()} 순서로 자동 순회해 아이콘으로 보여 줍니다.</li>
 *   <li>무기 1종을 선택하면 <b>교환권 1장 소모 + 해당 에고 무기 1자루(미귀속 0강)</b> 지급.</li>
 * </ul>
 */
public final class EgoSelectGui implements Listener {
    public static final int SIZE = 27;
    public static final int SLOT_INFO = 4;
    public static final int[] SLOT_WEAPONS = {11, 12, 13, 14, 15};
    public static final int SLOT_CLOSE = 22;

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;
    private static final String SEPARATOR = "<dark_gray>──────────────</dark_gray>";
    public static final String TITLE_PLAIN = "🎟 에고 무기 선택";

    /** 선택 GUI 홀더. */
    public static final class SelectHolder implements InventoryHolder {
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

    public EgoSelectGui(RoyRPGPlugin plugin, EgoService ego) {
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

    /** config에서 활성화된 에고 무기 (EgoWeapon.values() 순서 자동 순회). */
    public List<EgoWeapon> enabledWeapons() {
        List<EgoWeapon> list = new ArrayList<>();
        for (EgoWeapon def : EgoWeapon.values()) {
            if (cfg().egoWeaponEnabled(def.id())) {
                list.add(def);
            }
        }
        return list;
    }

    /** 슬롯에 해당하는 에고 ID (없으면 null). */
    public String weaponIdForSlot(int slot) {
        List<EgoWeapon> weapons = enabledWeapons();
        for (int i = 0; i < SLOT_WEAPONS.length && i < weapons.size(); i++) {
            if (SLOT_WEAPONS[i] == slot) {
                return weapons.get(i).id();
            }
        }
        return null;
    }

    public Inventory createInventory(Player player) {
        SelectHolder holder = new SelectHolder();
        Inventory inventory = Bukkit.createInventory(holder, SIZE,
                Msg.parse(Msg.template(plugin, "ego-select-ticket-title",
                        "<gradient:#a78bfa:#f472b6><bold>🎟 에고 무기 선택</bold></gradient>"), Map.of()));
        holder.setInventory(inventory);
        fill(player, inventory);
        return inventory;
    }

    public void fill(Player player, Inventory inventory) {
        if (inventory == null) {
            return;
        }
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        int tickets = player == null ? 0 : ego.items().countSelectTickets(player);
        inventory.setItem(SLOT_INFO, ItemUtil.create(Material.PAPER, 1,
                Msg.template(plugin, "ego-select-ticket-title",
                        "<gradient:#a78bfa:#f472b6><bold>🎟 에고 무기 선택</bold></gradient>"),
                List.of(Msg.template(plugin, "ego-select-ticket-info",
                                "<gray>원하는 에고 무기 1자루를 고르면 교환권 1장이 소모됩니다.</gray>"),
                        SEPARATOR,
                        "<gray>보유 교환권: <gold>" + tickets + "장</gold></gray>",
                        "<dark_gray>활성 에고 무기 " + enabledWeapons().size() + "종 (config 자동 순회)</dark_gray>"),
                false, -1, false, Map.of()));

        List<EgoWeapon> weapons = enabledWeapons();
        for (int i = 0; i < SLOT_WEAPONS.length && i < weapons.size(); i++) {
            EgoWeapon def = weapons.get(i);
            String egoId = def.id();
            String plain = ego.items().swordPlainName(egoId);
            ItemStack icon = ego.items().createWeapon(egoId, 0, "");
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                if (meta.lore() != null) {
                    lore.addAll(meta.lore());
                }
                lore.add(Msg.parse(SEPARATOR, Map.of()));
                lore.add(Msg.parse("<gold>[선택 교환]</gold> <yellow>▶ 클릭: " + plain + " 1자루 선택 (교환권 1장 소모)</yellow>", Map.of()));
                meta.lore(lore);
                icon.setItemMeta(meta);
            }
            inventory.setItem(SLOT_WEAPONS[i], icon);
        }
        inventory.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1,
                Msg.template(plugin, "ego-select-ticket-close", "<gray>닫기</gray>"),
                List.of("<dark_gray>교환권은 소모되지 않습니다.</dark_gray>"), false, -1, false, Map.of()));
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    /** 교환권 우클릭 → 선택 GUI. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.getHand() != null && event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null || player.isDead()) {
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!ego.items().isSelectTicket(hand)) {
            return;
        }
        event.setCancelled(true);
        open(player);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof SelectHolder)) {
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
        if (event.getView().getTopInventory().getHolder() instanceof SelectHolder) {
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
        String egoId = weaponIdForSlot(slot);
        if (egoId == null) {
            return false;
        }
        return select(player, egoId, inventory);
    }

    /** 선택 실행 — 교환권 1장 소모 + 해당 에고 무기 1자루(미귀속 0강) 지급. */
    public boolean select(Player player, String egoId, Inventory inventory) {
        if (player == null || egoId == null) {
            return false;
        }
        EgoWeapon def = EgoWeapon.byIdOrNull(egoId);
        if (def == null) {
            return false;
        }
        if (!cfg().egoWeaponEnabled(def.id())) {
            Msg.send(player, plugin, "ego-select-ticket-disabled", Map.of());
            return false;
        }
        if (ego.items().countSelectTickets(player) < 1) {
            Msg.send(player, plugin, "ego-select-ticket-none", Map.of());
            try {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.7f);
            } catch (RuntimeException ignored) {
                // 무시
            }
            return false;
        }
        if (!ego.items().consumeItem(player, EgoItemFactory.ITEM_SELECT_TICKET, 1)) {
            Msg.send(player, plugin, "ego-select-ticket-none", Map.of());
            return false;
        }
        ItemStack weapon = ego.items().createWeapon(def.id(), 0, "");
        ego.giveToPlayer(player, List.of(weapon));
        Msg.send(player, plugin, "ego-select-ticket-chosen", Map.of(
                "item", ego.items().swordDisplayName(def.id(), 0)));
        try {
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.3f);
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.7f, 1.2f);
        } catch (RuntimeException ignored) {
            // 무시
        }
        if (inventory != null) {
            fill(player, inventory);
        }
        try {
            player.closeInventory();
        } catch (RuntimeException ignored) {
            // 무시
        }
        return true;
    }
}
