package com.roy.roycore.title;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.ItemUtil;
import com.roy.roycore.util.Text;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * RoyCore 1.8.1 — 업적 칭호 27칸 GUI ({@code /roycore title}).
 *
 * <pre>
 *  [ ][ ][ ][ ][ ][ ][ ][ ][ ]
 *  [①][②][③][④][⑤][⑥][⑦][⑧][⑨]   ← 칭호 12종 (9~20번)
 *  [⑩][⑪][⑫][ ][해제][ ][닫기][ ][ ]
 * </pre>
 *
 * <ul>
 *   <li>해금된 칭호: 표시 이름 + 조건 + 장착 중 표시(반짝임). 클릭으로 장착, 장착 중인 칭호를 다시 클릭하면 해제.</li>
 *   <li>미해금 칭호: 회색 이름 + 장벽(BARRIER) 아이콘 + 해금 조건 로어.</li>
 *   <li>하단 22번 {@code [칭호 해제]} · 24번 {@code [닫기]}.</li>
 * </ul>
 */
public final class TitleGui implements Listener {
    public static final int SIZE = 27;
    public static final int SLOT_TITLE_START = 9;
    public static final int MAX_TITLES = 12;
    public static final int SLOT_UNEQUIP = 22;
    public static final int SLOT_CLOSE = 24;
    public static final String TITLE = "<gradient:#7f5af0:#2cb67d><bold>🏅 업적 칭호</bold></gradient>";

    private final RoyCorePlugin plugin;
    private final TitleService service;

    public TitleGui(RoyCorePlugin plugin, TitleService service) {
        this.plugin = plugin;
        this.service = service;
    }

    private static final class Holder implements InventoryHolder {
        Inventory inventory;
        List<String> titleIds = List.of();

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public void open(Player player) {
        if (player == null) {
            return;
        }
        player.openInventory(build(player));
    }

    /** 자동 검증에서도 바로 쓸 수 있게 인벤토리만 만들어 돌려줍니다. */
    public Inventory build(Player player) {
        Holder holder = new Holder();
        Inventory inv = Bukkit.createInventory(holder, SIZE, Text.parse(TITLE));
        holder.inventory = inv;
        ItemStack filler = ItemUtil.create(Material.GRAY_STAINED_GLASS_PANE, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inv.setItem(i, filler);
        }
        List<TitleDefinition> defs = service.definitions();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < defs.size() && i < MAX_TITLES; i++) {
            TitleDefinition def = defs.get(i);
            ids.add(def.id());
            inv.setItem(SLOT_TITLE_START + i, titleIcon(player, def));
        }
        holder.titleIds = List.copyOf(ids);
        inv.setItem(SLOT_UNEQUIP, unequipIcon(player));
        inv.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<yellow>닫기</yellow>", List.of(), false, -1, false, Map.of()));
        return inv;
    }

    private ItemStack titleIcon(Player player, TitleDefinition def) {
        boolean unlocked = player != null && service.isUnlocked(player.getUniqueId(), def.id());
        boolean active = player != null && def.id().equals(service.activeTitleId(player.getUniqueId()));
        if (!unlocked) {
            List<String> lore = new ArrayList<>();
            lore.add("<dark_gray>" + def.display() + "</dark_gray>");
            lore.add("<red>미해금</red>");
            lore.add("<gray>해금 조건: <white>" + def.condition() + "</white></gray>");
            return ItemUtil.create(Material.BARRIER, 1, "<dark_gray><bold>" + def.id() + "</bold></dark_gray>", lore, false, -1, false, Map.of());
        }
        List<String> lore = new ArrayList<>();
        lore.add("<gray>해금 조건: <white>" + def.condition() + "</white></gray>");
        lore.add("");
        if (active) {
            lore.add("<green>✔ 현재 장착 중</green> <gray>(클릭하면 해제)</gray>");
        } else {
            lore.add("<yellow>클릭: 이 칭호를 장착합니다</yellow>");
        }
        lore.add("<dark_gray>ID: " + def.id() + "</dark_gray>");
        Material icon = def.icon() == null ? Material.NAME_TAG : def.icon();
        return ItemUtil.create(icon, 1, def.display(), lore, active, -1, false, Map.of());
    }

    private ItemStack unequipIcon(Player player) {
        boolean hasActive = player != null && service.activeDisplay(player.getUniqueId()) != null;
        List<String> lore = new ArrayList<>();
        if (hasActive) {
            lore.add("<gray>현재 장착: " + service.activeDisplay(player.getUniqueId()) + "</gray>");
            lore.add("<yellow>클릭: 칭호를 해제합니다</yellow>");
        } else {
            lore.add("<dark_gray>장착 중인 칭호가 없습니다.</dark_gray>");
        }
        return ItemUtil.create(Material.LEVER, 1, "<yellow><bold>칭호 해제</bold></yellow>", lore, false, -1, false, Map.of());
    }

    // ------------------------------------------------------------------
    // 클릭 처리
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof Holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        handleClick(player, top, event.getRawSlot(), event.getClick());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    /** 자동 검증에서 직접 호출 가능한 클릭 처리. */
    public boolean handleClick(Player player, Inventory top, int rawSlot, ClickType clickType) {
        if (player == null || top == null || !(top.getHolder() instanceof Holder holder)) {
            return false;
        }
        if (rawSlot < 0 || rawSlot >= top.getSize()) {
            return false;
        }
        try {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6F, 1.0F);
        } catch (RuntimeException ignored) {
            // 소리 재생 실패 무시
        }
        if (rawSlot == SLOT_CLOSE) {
            player.closeInventory();
            return true;
        }
        if (rawSlot == SLOT_UNEQUIP) {
            if (service.unequip(player)) {
                plugin.configManager().send(player, "title-unequipped", Map.of());
            }
            open(player);
            return true;
        }
        int index = rawSlot - SLOT_TITLE_START;
        if (index < 0 || index >= holder.titleIds.size()) {
            return false;
        }
        String titleId = holder.titleIds.get(index);
        TitleDefinition def = service.definition(titleId);
        if (def == null) {
            return false;
        }
        if (!service.isUnlocked(player.getUniqueId(), titleId)) {
            plugin.configManager().send(player, "title-not-unlocked",
                    Map.of("title", def.display(), "condition", def.condition()));
            return true;
        }
        if (titleId.equals(service.activeTitleId(player.getUniqueId()))) {
            service.unequip(player);
            plugin.configManager().send(player, "title-unequipped", Map.of());
        } else if (service.equip(player, titleId)) {
            plugin.configManager().send(player, "title-equipped", Map.of("title", def.display()));
            try {
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.5F, 1.6F);
            } catch (RuntimeException ignored) {
                // 소리 재생 실패 무시
            }
        } else {
            plugin.configManager().send(player, "title-db-error", Map.of());
        }
        open(player);
        return true;
    }

    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory() != null
                    && player.getOpenInventory().getTopInventory().getHolder() instanceof Holder) {
                player.closeInventory();
            }
        }
    }
}
