package com.roy.roycore.grave;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.Text;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * 1.8.2 묘비 목록(27칸) · 상세(54칸) GUI.
 *
 * <ul>
 *   <li>목록: OPEN 묘비 최신순 최대 5기(11~15) · 추적 22 · 새로고침 23(INFO) · 닫기 26.</li>
 *   <li>상세: 0~44 원본 아이템 미리보기 · 45 뒤로 · 46 추적 · 47 회수(반경 3블록 안에서만) · 48 좌표 복사 · 53 닫기.</li>
 *   <li>모든 클릭은 {@link #handleClick(Player, Inventory, int)}로 처리하며 홀더가 다르면 취소만 합니다(아이템 탈취 차단).</li>
 * </ul>
 */
public final class GraveListGui implements Listener {
    public enum Mode { INFO, TELEPORT }

    private static final int SIZE_LIST = 27;
    private static final int SIZE_DETAIL = 54;
    private static final int SLOT_FIRST = 11;
    private static final int SLOT_TRACK = 22;
    private static final int SLOT_REFRESH = 23;
    private static final int SLOT_CLOSE = 26;
    private static final int DETAIL_BACK = 45;
    private static final int DETAIL_TRACK = 46;
    private static final int DETAIL_CLAIM = 47;
    private static final int DETAIL_COPY = 48;
    private static final int DETAIL_CLOSE = 53;
    private static final DateTimeFormatter KST = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.of("Asia/Seoul"));

    private final RoyCorePlugin plugin;
    private final GraveService service;

    public GraveListGui(RoyCorePlugin plugin, GraveService service) {
        this.plugin = plugin;
        this.service = service;
    }

    public static final class GraveListHolder implements InventoryHolder {
        private final Mode mode;
        private final UUID owner;
        private final Runnable onBack;
        private Inventory inventory;

        GraveListHolder(Mode mode, UUID owner, Runnable onBack) {
            this.mode = mode;
            this.owner = owner;
            this.onBack = onBack;
        }

        public Mode mode() { return mode; }
        public UUID owner() { return owner; }
        public Runnable onBack() { return onBack; }

        @Override
        public Inventory getInventory() { return inventory; }
    }

    public static final class GraveDetailHolder implements InventoryHolder {
        private final Mode mode;
        private final UUID owner;
        private final long graveId;
        private Inventory inventory;

        GraveDetailHolder(Mode mode, UUID owner, long graveId) {
            this.mode = mode;
            this.owner = owner;
            this.graveId = graveId;
        }

        public Mode mode() { return mode; }
        public UUID owner() { return owner; }
        public long graveId() { return graveId; }

        @Override
        public Inventory getInventory() { return inventory; }
    }

    // ------------------------------------------------------------------
    // 목록 GUI
    // ------------------------------------------------------------------

    public boolean open(Player player, Mode mode) {
        return open(player, mode, null);
    }

    public boolean open(Player player, Mode mode, Runnable onBack) {
        if (player == null) {
            return false;
        }
        List<GraveRecord> open;
        try {
            open = service.repository().listOpenMetaByOwner(player.getUniqueId());
        } catch (RuntimeException | java.sql.SQLException ex) {
            plugin.getLogger().warning("[Grave] 묘비 목록 조회 실패: " + ex);
            plugin.configManager().send(player, "grave-db-error", Map.of());
            return false;
        }
        GraveListHolder holder = new GraveListHolder(mode, player.getUniqueId(), onBack);
        String titleKey = mode == Mode.TELEPORT ? "grave-list-title-teleport" : "grave-list-title-info";
        Inventory inv = Bukkit.createInventory(holder, SIZE_LIST, plugin.configManager().rawMsg(titleKey, Map.of()));
        holder.inventory = inv;
        long now = System.currentTimeMillis();
        for (int i = 0; i < SIZE_LIST; i++) {
            inv.setItem(i, filler());
        }
        if (open.isEmpty()) {
            inv.setItem(13, icon(Material.BARRIER, plugin.configManager().rawMsg("grave-list-empty", Map.of()), List.of(), false));
        } else {
            for (int i = 0; i < Math.min(5, open.size()); i++) {
                inv.setItem(SLOT_FIRST + i, listIcon(open.get(i), mode, i + 1, now));
            }
        }
        inv.setItem(SLOT_TRACK, icon(Material.COMPASS,
                plugin.configManager().rawMsg("grave-list-button-track", Map.of()),
                List.of(Text.parse("<gray>가장 최근 묘비를 추적합니다.</gray>")), false));
        if (mode == Mode.INFO) {
            inv.setItem(SLOT_REFRESH, icon(Material.SUNFLOWER,
                    plugin.configManager().rawMsg("grave-list-button-refresh", Map.of()), List.of(), false));
        }
        inv.setItem(SLOT_CLOSE, icon(Material.BARRIER,
                plugin.configManager().rawMsg("grave-list-button-close", Map.of()), List.of(), false));
        player.openInventory(inv);
        return true;
    }

    private ItemStack listIcon(GraveRecord grave, Mode mode, int order, long now) {
        Material material = grave.xpOnly() ? Material.EXPERIENCE_BOTTLE : Material.CHEST;
        Map<String, String> ph = basePlaceholders(grave, now);
        List<Component> lore = new ArrayList<>();
        lore.add(plugin.configManager().rawMsg("grave-list-lore-location", ph));
        lore.add(plugin.configManager().rawMsg("grave-list-lore-created", ph));
        lore.add(plugin.configManager().rawMsg("grave-list-lore-remaining", ph));
        if (grave.xpOnly()) {
            lore.add(plugin.configManager().rawMsg("grave-list-lore-xp-only", ph));
        } else {
            lore.add(plugin.configManager().rawMsg("grave-list-lore-contents", ph));
        }
        boolean protect = now < grave.createdAt() + service.cfg().ownerOnlyHours() * 3_600_000L;
        lore.add(plugin.configManager().rawMsg(protect ? "grave-list-lore-protection-owner" : "grave-list-lore-protection-open", ph));
        lore.add(plugin.configManager().rawMsg(mode == Mode.TELEPORT ? "grave-list-lore-usage-teleport" : "grave-list-lore-usage-info", ph));
        Component name = plugin.configManager().rawMsg("grave-list-item-name", ph);
        return icon(material, name, lore, true, order);
    }

    private Map<String, String> basePlaceholders(GraveRecord grave, long now) {
        Map<String, String> ph = new java.util.HashMap<>();
        ph.put("id", String.valueOf(grave.id()));
        ph.put("owner", grave.ownerName());
        ph.put("world", grave.world());
        ph.put("x", String.valueOf(grave.x()));
        ph.put("y", String.valueOf(grave.y()));
        ph.put("z", String.valueOf(grave.z()));
        ph.put("stacks", String.valueOf(grave.itemCount()));
        ph.put("xp", String.valueOf(grave.xp()));
        ph.put("remaining", GraveConfig.formatRemaining(grave.remainingMillis(now)));
        long protectMs = Math.max(0L, grave.createdAt() + service.cfg().ownerOnlyHours() * 3_600_000L - now);
        ph.put("hours", String.valueOf((protectMs + 3_599_999L) / 3_600_000L));
        ph.put("time", KST.format(Instant.ofEpochMilli(grave.createdAt())));
        ph.put("radius", String.valueOf(service.cfg().claimRadius()));
        String items = "0";
        try {
            byte[] blob = service.repository().loadBlob(grave.id());
            if (blob != null && blob.length > 0) {
                ItemStack[] arr = ItemStack.deserializeItemsFromBytes(blob);
                int total = 0;
                for (ItemStack s : arr) {
                    if (s != null) {
                        total += s.getAmount();
                    }
                }
                items = String.valueOf(total);
            }
        } catch (RuntimeException | java.sql.SQLException ignored) {
            // 미리보기 합계 실패는 무시
        }
        ph.put("items", items);
        return ph;
    }

    // ------------------------------------------------------------------
    // 상세 GUI
    // ------------------------------------------------------------------

    public boolean openDetail(Player player, long graveId, Mode mode) {
        if (player == null) {
            return false;
        }
        GraveRecord grave = service.openMeta(graveId);
        if (grave == null) {
            plugin.configManager().send(player, "grave-claim-none", Map.of());
            open(player, mode);
            return false;
        }
        GraveDetailHolder holder = new GraveDetailHolder(mode, player.getUniqueId(), graveId);
        Inventory inv = Bukkit.createInventory(holder, SIZE_DETAIL, plugin.configManager().rawMsg("grave-detail-title",
                Map.of("id", String.valueOf(graveId))));
        holder.inventory = inv;
        long now = System.currentTimeMillis();
        // 0~44: items_blob 역직렬화 결과를 원본 스택 그대로 아이콘 표시(미리보기 전용)
        try {
            byte[] blob = service.repository().loadBlob(graveId);
            if (blob != null && blob.length > 0) {
                ItemStack[] arr = ItemStack.deserializeItemsFromBytes(blob);
                int slot = 0;
                for (ItemStack s : arr) {
                    if (s != null && slot < DETAIL_BACK) {
                        inv.setItem(slot++, s.clone());
                    }
                }
            }
        } catch (RuntimeException | java.sql.SQLException ex) {
            inv.setItem(22, icon(Material.BARRIER, Text.parse("<red>아이템 정보를 불러오지 못했습니다.</red>"), List.of(), false));
        }
        for (int i = DETAIL_BACK; i < SIZE_DETAIL; i++) {
            inv.setItem(i, filler());
        }
        Map<String, String> ph = basePlaceholders(grave, now);
        inv.setItem(DETAIL_BACK, icon(Material.ARROW, plugin.configManager().rawMsg("grave-list-button-back", Map.of()),
                List.of(plugin.configManager().rawMsg("grave-detail-lore-back", ph)), false));
        inv.setItem(DETAIL_TRACK, icon(Material.COMPASS, plugin.configManager().rawMsg("grave-detail-button-track", ph), List.of(), false));
        boolean inRange = service.withinClaimRadius(player, grave);
        inv.setItem(DETAIL_CLAIM, inRange
                ? icon(Material.CHEST, plugin.configManager().rawMsg("grave-detail-button-claim", ph), List.of(), true)
                : icon(Material.BARRIER, plugin.configManager().rawMsg("grave-detail-button-claim-off", ph), List.of(), false));
        inv.setItem(DETAIL_COPY, icon(Material.PAPER, plugin.configManager().rawMsg("grave-detail-button-copy", ph), List.of(), false));
        inv.setItem(DETAIL_CLOSE, icon(Material.BARRIER, plugin.configManager().rawMsg("grave-detail-button-close", Map.of()), List.of(), false));
        player.openInventory(inv);
        return true;
    }

    // ------------------------------------------------------------------
    // 클릭 처리
    // ------------------------------------------------------------------

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        if (top == null || !(top.getHolder() instanceof GraveListHolder) && !(top.getHolder() instanceof GraveDetailHolder)) {
            return;
        }
        event.setCancelled(true);
        handleClick(player, top, event.getRawSlot());
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (top != null && (top.getHolder() instanceof GraveListHolder || top.getHolder() instanceof GraveDetailHolder)) {
            event.setCancelled(true);
        }
    }

    /** GUI 클릭 1건 처리(테스트에서 직접 호출 가능). 처리했으면 true. */
    public boolean handleClick(Player player, Inventory top, int slot) {
        if (player == null || top == null) {
            return false;
        }
        if (slot < 0 || slot >= top.getSize()) {
            return false;
        }
        if (top.getHolder() instanceof GraveListHolder holder) {
            if (!holder.owner().equals(player.getUniqueId())) {
                return false;
            }
            if (slot == SLOT_CLOSE) {
                player.closeInventory();
                return true;
            }
            if (slot == SLOT_TRACK) {
                List<GraveRecord> open = openList(player);
                if (open.isEmpty()) {
                    plugin.configManager().send(player, "grave-track-none", Map.of());
                } else {
                    service.tracker().track(player, open.get(0).id(), true);
                }
                return true;
            }
            if (slot == SLOT_REFRESH && holder.mode() == Mode.INFO) {
                open(player, Mode.INFO, holder.onBack());
                return true;
            }
            if (slot >= SLOT_FIRST && slot < SLOT_FIRST + 5) {
                List<GraveRecord> open = openList(player);
                int index = slot - SLOT_FIRST;
                if (index >= open.size()) {
                    return false;
                }
                GraveRecord grave = open.get(index);
                if (holder.mode() == Mode.TELEPORT) {
                    service.scroll().tryTeleport(player, grave.id());
                } else {
                    openDetail(player, grave.id(), Mode.INFO);
                }
                return true;
            }
            return false;
        }
        if (top.getHolder() instanceof GraveDetailHolder holder) {
            if (!holder.owner().equals(player.getUniqueId())) {
                return false;
            }
            long graveId = holder.graveId();
            if (slot == DETAIL_CLOSE) {
                player.closeInventory();
                return true;
            }
            if (slot == DETAIL_BACK) {
                open(player, holder.mode());
                return true;
            }
            if (slot == DETAIL_TRACK) {
                service.tracker().track(player, graveId, true);
                return true;
            }
            if (slot == DETAIL_CLAIM) {
                GraveRecord grave = service.openMeta(graveId);
                if (grave == null) {
                    plugin.configManager().send(player, "grave-claim-none", Map.of());
                    return true;
                }
                if (!service.withinClaimRadius(player, grave)) {
                    plugin.configManager().send(player, "grave-claim-near-none", Map.of(
                            "radius", String.valueOf(service.cfg().claimRadius())));
                    return true;
                }
                service.claimGrave(player, graveId, "gui");
                return true;
            }
            if (slot == DETAIL_COPY) {
                GraveRecord grave = service.openMeta(graveId);
                if (grave != null) {
                    plugin.configManager().send(player, "grave-detail-coords", Map.of(
                            "world", grave.world(), "x", String.valueOf(grave.x()),
                            "y", String.valueOf(grave.y()), "z", String.valueOf(grave.z())));
                }
                return true;
            }
            // 0~44 미리보기 클릭은 동작 없음
            return slot < DETAIL_BACK;
        }
        return false;
    }

    private List<GraveRecord> openList(Player player) {
        try {
            return service.repository().listOpenMetaByOwner(player.getUniqueId());
        } catch (RuntimeException | java.sql.SQLException ex) {
            return List.of();
        }
    }

    /** 열려 있는 묘비 GUI를 모두 닫습니다(서버 종료 시). */
    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                var view = player.getOpenInventory();
                if (view != null && (view.getTopInventory().getHolder() instanceof GraveListHolder
                        || view.getTopInventory().getHolder() instanceof GraveDetailHolder)) {
                    player.closeInventory();
                }
            } catch (RuntimeException ignored) {
                // 이미 닫힌 화면
            }
        }
    }

    private static ItemStack filler() {
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = pane.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(" "));
            meta.setEnchantmentGlintOverride(false);
            pane.setItemMeta(meta);
        }
        return pane;
    }

    private static ItemStack icon(Material material, Component name, List<Component> lore, boolean glow) {
        return icon(material, name, lore, glow, 1);
    }

    private static ItemStack icon(Material material, Component name, List<Component> lore, boolean glow, int amount) {
        ItemStack item = new ItemStack(material, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(name);
            if (lore != null && !lore.isEmpty()) {
                meta.lore(lore);
            }
            if (glow) {
                meta.setEnchantmentGlintOverride(Boolean.TRUE);
            }
            item.setItemMeta(meta);
        }
        return item;
    }
}
