package com.roy.royrpg.ego;

import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.tower.TowerItemFactory;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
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
import org.bukkit.inventory.meta.ItemMeta;

/**
 * 0.10.1 Haven 대장장이 NPC GUI (36칸 · 4줄).
 *
 * <ul>
 *   <li>[⚔ 화염 에고 검 제작] — 재료 5개 → 에고 검 1자루 (미귀속)</li>
 *   <li>[✦ 각성석 교환] — 각성석 파편 5개 → 각성석 1개</li>
 *   <li>[🎫 무한의 탑 입장권] — 모든 유저. 일반 유저는 출석 코인 차감(기본 30 · RoyCore 상점과 동일 가격),
 *       OP는 코인 차감 없이 무료로 1장 지급 (lore에 [OP 무료 테스트]).</li>
 *   <li>[OP 전용 테스트 4칸] — OP(player.isOp)에게만 보이는 하단 줄 28·30·32·34번 칸:
 *       에고 재료 · 각성석 파편 · 각성석(클릭 1개 · Shift+클릭 5개) · 화염 에고 검 1자루(미귀속).
 *       non-OP는 칸 자체가 보이지 않고, 강제 패킷 클릭도 서버에서 거부합니다.</li>
 * </ul>
 */
public final class EgoNpcGui implements Listener {
    public static final int SIZE = 36;
    public static final int SLOT_INFO = 4;
    public static final int SLOT_CRAFT = 11;
    public static final int SLOT_EXCHANGE = 15;
    public static final int SLOT_TICKET = 22;
    public static final int SLOT_CLOSE = 35;
    /** 0.10.1: OP 전용 테스트 무료 구매 4칸 (하단 줄 28·30·32·34 — 가운데 31 기준 대칭). */
    public static final int SLOT_OP_MATERIAL = 28;
    public static final int SLOT_OP_FRAGMENT = 30;
    public static final int SLOT_OP_STONE = 32;
    public static final int SLOT_OP_SWORD = 34;
    /** OP 테스트 아이템 Shift+클릭 지급 수량. */
    public static final int OP_SHIFT_AMOUNT = 5;

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;
    private static final String TITLE = "<gold><bold>⚒ 대장장이</bold></gold> <gray>· 화염 에고 무기</gray>";
    private static final String SEPARATOR = "<dark_gray>──────────────</dark_gray>";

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

    /** 내용을 다시 채웁니다 (제작·교환·구매 후 보유 수량 갱신). */
    public void fillInventory(Player player, Inventory inventory) {
        if (inventory == null) {
            return;
        }
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, java.util.Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        EgoItemFactory items = ego.items();
        // 0.10.3: 고정 문구 '화염 에고 검' 대신 설정된 에고 검 이름을 사용합니다 ([에고] 적염도).
        String swordName = items.swordPlainName(RpgConfig.EGO_FLAME_SWORD);
        int craftCost = cfg().egoSwordMaterialCost();
        int exchangeCost = cfg().egoStoneFragmentCost();
        int materials = items.countItem(player, EgoItemFactory.ITEM_MATERIAL);
        int fragments = items.countItem(player, EgoItemFactory.ITEM_FRAGMENT);
        int stones = items.countItem(player, EgoItemFactory.ITEM_STONE);
        int tickets = TowerItemFactory.countTickets(player);

        inventory.setItem(SLOT_INFO, ItemUtil.create(Material.BLAZE_POWDER, 1,
                "<gold><bold>⚒ 대장장이</bold></gold>",
                List.of("<gray>화염 에고 무기의 재료로 <white>에고 검</white>을 만들고</gray>",
                        "<gray>파편을 모아 <white>각성석</white>으로 바꿔 줍니다.</gray>",
                        "<dark_gray>──────────────</dark_gray>",
                        "<gray>보유 재료: <yellow>" + materials + "개</yellow></gray>",
                        "<gray>보유 파편: <light_purple>" + fragments + "개</light_purple></gray>",
                        "<gray>보유 각성석: <gold>" + stones + "개</gold></gray>",
                        "<gray>보유 탑 입장권: <white>" + tickets + "장</white></gray>"),
                true, -1, false, java.util.Map.of()));

        boolean canCraft = materials >= craftCost;
        inventory.setItem(SLOT_CRAFT, ItemUtil.create(Material.NETHERITE_SWORD, 1,
                "<gold><bold>⚔ " + swordName + " 제작</bold></gold>",
                List.of("<gray>재료 <yellow>" + craftCost + "개</yellow> → <white>" + swordName + " 1자루</white></gray>",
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

        // 0.10.1: 무한의 탑 입장권 — 모든 유저에게 노출. 일반 유저는 코인 차감, OP는 무료 테스트.
        boolean opFree = player != null && player.isOp();
        long ticketCost = ego.towerTicketCost();
        long balance = opFree ? 0L : ego.attendanceBalance(player);
        List<String> ticketLore = new ArrayList<>();
        ticketLore.add("<gray>무한의 탑 입장권 <white>1장</white>을 구매합니다.</gray>");
        ticketLore.add("<gray>로비 탑 독서대에서 탑에 입장할 때 1장이 소모됩니다.</gray>");
        ticketLore.add(SEPARATOR);
        if (opFree) {
            ticketLore.add("<gold>[OP 무료 테스트]</gold> <yellow>무료 (코인 차감 없음)</yellow>");
            ticketLore.add("<yellow>▶ 클릭해서 무료로 받기</yellow>");
        } else {
            ticketLore.add("<yellow>가격: " + ticketCost + " 코인</yellow>");
            ticketLore.add("<gray>내 잔액: " + balance + " 코인</gray>");
            ticketLore.add(balance >= ticketCost ? "<yellow>▶ 클릭해서 구매</yellow>" : "<red>코인이 부족합니다.</red>");
        }
        inventory.setItem(SLOT_TICKET, ItemUtil.create(TowerItemFactory.TICKET_MATERIAL, 1,
                TowerItemFactory.TICKET_NAME, ticketLore, true, -1, false, java.util.Map.of()));

        // 0.10.1: OP 전용 테스트 무료 구매 4칸 — OP에게만 표시됩니다. (non-OP에게는 회색 유리판 그대로)
        if (opFree) {
            inventory.setItem(SLOT_OP_MATERIAL, withOpLore(
                    () -> items.createItem(EgoItemFactory.ITEM_MATERIAL, 1),
                    "<yellow>▶ 클릭: 1개 · Shift+클릭: " + OP_SHIFT_AMOUNT + "개</yellow>"));
            inventory.setItem(SLOT_OP_FRAGMENT, withOpLore(
                    () -> items.createItem(EgoItemFactory.ITEM_FRAGMENT, 1),
                    "<yellow>▶ 클릭: 1개 · Shift+클릭: " + OP_SHIFT_AMOUNT + "개</yellow>"));
            inventory.setItem(SLOT_OP_STONE, withOpLore(
                    () -> items.createItem(EgoItemFactory.ITEM_STONE, 1),
                    "<yellow>▶ 클릭: 1개 · Shift+클릭: " + OP_SHIFT_AMOUNT + "개</yellow>"));
            inventory.setItem(SLOT_OP_SWORD, withOpLore(
                    () -> items.createSword(RpgConfig.EGO_FLAME_SWORD, 0, ""),
                    "<yellow>▶ 클릭: " + swordName + " 1자루 (미귀속)</yellow>"));
        }

        inventory.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<gray>닫기</gray>",
                List.of("<dark_gray>대장장이 창을 닫습니다.</dark_gray>"), false, -1, false, java.util.Map.of()));
    }

    /** 아이템 원본 lore 끝에 OP 무료 테스트 안내를 덧붙입니다. (아이콘은 실제 지급 아이템과 같은 모양) */
    private static ItemStack withOpLore(Supplier<ItemStack> creator, String actionLine) {
        ItemStack stack = creator.get();
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            List<Component> lore = new ArrayList<>();
            if (meta.lore() != null) {
                lore.addAll(meta.lore());
            }
            lore.add(Msg.parse(SEPARATOR, Map.of()));
            lore.add(Msg.parse("<gold>[OP 무료 테스트]</gold> <gray>코인·재료 차감 없음</gray>", Map.of()));
            lore.add(Msg.parse(actionLine, Map.of()));
            meta.lore(lore);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    /** 이 칸이 OP 전용 테스트 무료 구매 칸인지. */
    public static boolean isOpSlot(int slot) {
        return slot == SLOT_OP_MATERIAL || slot == SLOT_OP_FRAGMENT
                || slot == SLOT_OP_STONE || slot == SLOT_OP_SWORD;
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
        handleClick(player, top, event.getRawSlot(), event.isShiftClick());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof CraftHolder) {
            event.setCancelled(true);
        }
    }

    /** 슬롯 클릭 처리 (자동 검증에서 직접 호출 가능 · Shift 없이 클릭한 것과 같습니다). */
    public boolean handleClick(Player player, Inventory inventory, int slot) {
        return handleClick(player, inventory, slot, false);
    }

    /**
     * 슬롯 클릭 처리 — shift가 true면 OP 무료 테스트 아이템을 5개 지급합니다.
     * (OP 전용 칸은 서버단에서 한 번 더 {@code player.isOp()}를 검증합니다)
     */
    public boolean handleClick(Player player, Inventory inventory, int slot, boolean shift) {
        if (player == null) {
            return false;
        }
        if (isOpSlot(slot)) {
            if (!player.isOp()) {
                // OP 전용 칸은 non-OP에게 보이지 않지만, 강제 패킷 클릭도 서버에서 거부합니다.
                Msg.send(player, plugin, "ego-op-only", Map.of());
                return false;
            }
            int amount = shift ? OP_SHIFT_AMOUNT : 1;
            boolean ok;
            if (slot == SLOT_OP_MATERIAL) {
                ok = ego.grantOpTestItem(player, EgoItemFactory.ITEM_MATERIAL, false, amount);
            } else if (slot == SLOT_OP_FRAGMENT) {
                ok = ego.grantOpTestItem(player, EgoItemFactory.ITEM_FRAGMENT, false, amount);
            } else if (slot == SLOT_OP_STONE) {
                ok = ego.grantOpTestItem(player, EgoItemFactory.ITEM_STONE, false, amount);
            } else {
                ok = ego.grantOpTestItem(player, null, true, 1);
            }
            fillInventory(player, inventory);
            return ok;
        }
        if (slot == SLOT_TICKET) {
            boolean ok = ego.buyTowerTicket(player);
            fillInventory(player, inventory);
            return ok;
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
