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
 * 0.10.1 → 0.12.0 Haven 대장장이 NPC GUI (54칸 · 6줄 · 에고 무기 5종 공용).
 *
 * <pre>
 *  [4] 안내
 *  [9][11][13][15][17] 에고 무기 제작 5칸 — [에고] 적염도 · 천뢰부 · 빙월궁 · 진천 · 갓이터 (재료 5개 → 1자루 · 미귀속)
 *  [20] 각성석 교환 (파편 5개 → 각성석 1개)   [24] 무한의 탑 입장권 (일반 30코인 · OP 무료)
 *  [28][30][32] OP 테스트 재료·파편·각성석
 *  [36][38][40][42][44] OP 테스트 에고 무기 5종 (적염도 · 천뢰부 · 빙월궁 · 진천 · 갓이터)
 *  [47] 🛡️ 전설 방어구 공방 (0.15.0 — 클릭 시 전설 방어구 제작 GUI 오픈)
 *  [49] 📖 에고 무기 도감 (0.13.0 — 클릭 시 도감 GUI 오픈)
 *  [53] 닫기
 * </pre>
 *
 * <p>OP 전용 칸은 OP(player.isOp)에게만 보이며 non-OP가 강제 패킷으로 클릭해도 서버에서 거부합니다.</p>
 */
public final class EgoNpcGui implements Listener {
    public static final int SIZE = 54;
    public static final int SLOT_INFO = 4;
    /** 0.12.0: 제작 5칸 — EgoWeapon.values() 순서(적염도 · 천뢰부 · 빙월궁 · 진천 · 갓이터). */
    public static final int[] SLOT_CRAFT_WEAPONS = {9, 11, 13, 15, 17};
    /** 0.10.x 호환: 첫 번째 제작 칸(적염도). */
    public static final int SLOT_CRAFT = SLOT_CRAFT_WEAPONS[0];
    public static final int SLOT_EXCHANGE = 20;
    public static final int SLOT_TICKET = 24;
    /** 0.13.0: 에고 무기 도감 버튼 — 기존 54칸 레이아웃을 구지 않고 비어 있던 하단 중앙 칸(49)을 씁니다. */
    public static final int SLOT_CODEX = 49;
    /** 0.15.0: 🛡️ 전설 방어구 공방 버튼 — 비어 있던 47번 칸. */
    public static final int SLOT_LEGENDARY_ARMOR = 47;
    public static final int SLOT_CLOSE = 53;
    /** 0.10.1: OP 전용 테스트 재료 3칸. */
    public static final int SLOT_OP_MATERIAL = 28;
    public static final int SLOT_OP_FRAGMENT = 30;
    public static final int SLOT_OP_STONE = 32;
    /** 0.12.0: OP 전용 테스트 에고 무기 5칸 — EgoWeapon.values() 순서. */
    public static final int[] SLOT_OP_WEAPONS = {36, 38, 40, 42, 44};
    /** 0.10.x 호환: 첫 번째 OP 무기 칸(적염도). */
    public static final int SLOT_OP_SWORD = SLOT_OP_WEAPONS[0];
    /** OP 테스트 아이템 Shift+클릭 지급 수량. */
    public static final int OP_SHIFT_AMOUNT = 5;

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;
    public static final String TITLE_PLAIN = "⚒ 대장장이 · 에고 무기";
    private static final String TITLE = "<gold><bold>⚒ 대장장이</bold></gold> <gray>· 에고 무기</gray>";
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
        Inventory inventory = Bukkit.createInventory(holder, SIZE, Msg.parse(TITLE, Map.of()));
        holder.setInventory(inventory);
        fillInventory(player, inventory);
        return inventory;
    }

    /** 제작 칸 번호에 해당하는 에고 무기 (없으면 null). */
    public static String craftEgoIdForSlot(int slot) {
        EgoWeapon[] weapons = EgoWeapon.values();
        for (int i = 0; i < SLOT_CRAFT_WEAPONS.length && i < weapons.length; i++) {
            if (SLOT_CRAFT_WEAPONS[i] == slot) {
                return weapons[i].id();
            }
        }
        return null;
    }

    /** OP 무기 칸 번호에 해당하는 에고 무기 (없으면 null). */
    public static String opEgoIdForSlot(int slot) {
        EgoWeapon[] weapons = EgoWeapon.values();
        for (int i = 0; i < SLOT_OP_WEAPONS.length && i < weapons.length; i++) {
            if (SLOT_OP_WEAPONS[i] == slot) {
                return weapons[i].id();
            }
        }
        return null;
    }

    /** 내용을 다시 채웁니다 (제작·교환·구매 후 보유 수량 갱신). */
    public void fillInventory(Player player, Inventory inventory) {
        if (inventory == null) {
            return;
        }
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        EgoItemFactory items = ego.items();
        int craftCost = cfg().egoSwordMaterialCost();
        int exchangeCost = cfg().egoStoneFragmentCost();
        int materials = items.countItem(player, EgoItemFactory.ITEM_MATERIAL);
        int fragments = items.countItem(player, EgoItemFactory.ITEM_FRAGMENT);
        int stones = items.countItem(player, EgoItemFactory.ITEM_STONE);
        int tickets = TowerItemFactory.countTickets(player);
        boolean canCraft = materials >= craftCost;
        boolean opFree = player != null && player.isOp();

        inventory.setItem(SLOT_INFO, ItemUtil.create(Material.BLAZE_POWDER, 1,
                "<gold><bold>⚒ 대장장이</bold></gold>",
                List.of("<gray>에고 무기 5종을 만들고, 파편을 모아 <white>각성석</white>으로 바꿔 줍니다.</gray>",
                        "<dark_gray>에고 무기 5종 제작 · 각성석 교환</dark_gray>",
                        SEPARATOR,
                        "<gray>보유 재료: <yellow>" + materials + "개</yellow></gray>",
                        "<gray>보유 파편: <light_purple>" + fragments + "개</light_purple></gray>",
                        "<gray>보유 각성석: <gold>" + stones + "개</gold></gray>",
                        "<gray>보유 탑 입장권: <white>" + tickets + "장</white></gray>"),
                true, -1, false, Map.of()));

        // 0.12.0: 에고 무기 5종 제작 칸
        EgoWeapon[] weapons = EgoWeapon.values();
        for (int i = 0; i < SLOT_CRAFT_WEAPONS.length && i < weapons.length; i++) {
            EgoWeapon def = weapons[i];
            String id = def.id();
            String weaponName = items.swordPlainName(id);
            Material icon = cfg().egoSwordMaterial(id);
            boolean enabled = cfg().egoWeaponEnabled(id);
            List<String> lore = new ArrayList<>();
            lore.add("<gray>재료 <yellow>" + craftCost + "개</yellow> → <white>" + weaponName + " 1자루</white></gray>");
            lore.add("<gray>제작한 무기는 <white>미귀속</white> 상태입니다.</gray>");
            lore.add("<gray>처음 사용하는 플레이어에게 귀속됩니다.</gray>");
            lore.add("<gray>착용 조건: " + def.categoryLabel() + " 숙련도 Lv." + cfg().egoRequiredLevel(id) + " 이상</gray>");
            lore.add("<gray>보유 재료: <yellow>" + materials + " / " + craftCost + "</yellow></gray>");
            if (!enabled) {
                lore.add("<red>이 무기는 비활성화되어 있습니다.</red>");
            } else if (canCraft) {
                lore.add("<yellow>▶ 클릭해서 제작</yellow>");
            } else {
                lore.add("<red>재료가 부족합니다.</red>");
            }
            // 0.12.2: 제작 칸 아이콘에도 실제 에고 무기 item_model(tier0: roymc:ego_*)을 적용합니다.
            // ( 전에는 ItemUtil.create(재료, 1, ...)만 써서 바닐라 네더라이트 그림이 나왔습니다 )
            ItemStack craftIcon = ItemUtil.create(icon, 1,
                    "<gold><bold>⚔ " + weaponName + " 제작</bold></gold>",
                    lore, canCraft && enabled, -1, false, Map.of());
            applyItemModel(craftIcon, cfg().egoItemModel(id, 0));
            inventory.setItem(SLOT_CRAFT_WEAPONS[i], craftIcon);
        }

        boolean canExchange = fragments >= exchangeCost;
        inventory.setItem(SLOT_EXCHANGE, ItemUtil.create(Material.NETHER_STAR, 1,
                "<aqua><bold>✦ 각성석 교환</bold></aqua>",
                List.of("<gray>각성석 파편 <light_purple>" + exchangeCost + "개</light_purple> → <gold>각성석 1개</gold></gray>",
                        "<gray>각성석은 강화 모루에서 <white>1~3강</white> 강화에 사용합니다. (4~5강은 보스 전용 재료 · 전용 보스가 없는 무기는 4~5강도 각성석)</gray>",
                        "<gray>보유 파편: <light_purple>" + fragments + " / " + exchangeCost + "</light_purple></gray>",
                        canExchange ? "<yellow>▶ 클릭해서 교환</yellow>"
                                : "<red>파편이 부족합니다.</red>"),
                canExchange, -1, false, Map.of()));

        // 0.10.1: 무한의 탑 입장권 — 모든 유저에게 노출. 일반 유저는 코인 차감, OP는 무료 테스트.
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
                TowerItemFactory.TICKET_NAME, ticketLore, true, -1, false, Map.of()));

        // OP 전용 테스트 무료 구매 칸 — OP에게만 표시됩니다. (non-OP에게는 회색 유리판 그대로)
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
            for (int i = 0; i < SLOT_OP_WEAPONS.length && i < weapons.length; i++) {
                EgoWeapon def = weapons[i];
                String id = def.id();
                inventory.setItem(SLOT_OP_WEAPONS[i], withOpLore(
                        () -> items.createWeapon(id, 0, ""),
                        "<yellow>▶ 클릭: " + items.swordPlainName(id) + " 1자루 (미귀속)</yellow>"));
            }
        }

        if (plugin.legendaryArmorGui() != null) {
            boolean armorOn = plugin.legendaryArmorService() != null && plugin.legendaryArmorService().enabled();
            List<String> armorLore = new ArrayList<>();
            armorLore.add("<gray>다이아 방어구 + 에고 파편 + 보스 전용 재료로 <white>전설 방어구 4세트</white>를 만듭니다.</gray>");
            armorLore.add("<gray>염화 · 거신 · 뇌신 · 설원 갑옷 (2 / 3 / 4세트 효과)</gray>");
            armorLore.add(armorOn ? "<yellow>▶ 클릭: 🛡️ 전설 방어구 공방 열기</yellow>"
                    : "<red>전설 방어구 시스템이 config에서 비활성화되어 있습니다.</red>");
            ItemStack armorBtn = ItemUtil.create(Material.SMITHING_TABLE, 1,
                    "<gradient:#fbbf24:#f97316><bold>🛡️ 전설 방어구 공방</bold></gradient>", armorLore,
                    armorOn, -1, false, Map.of());
            applyItemModel(armorBtn, "roymc:flame_chestplate");
            inventory.setItem(SLOT_LEGENDARY_ARMOR, armorBtn);
        }
        inventory.setItem(SLOT_CODEX, ItemUtil.create(Material.BOOK, 1,
                "<gold><bold>📖 에고 무기 도감</bold></gold>",
                List.of("<gray>등록된 에고 무기 5종의 능력치·스킬·각성 효과를 한눈에 봅니다.</gray>",
                        "<gray>무기를 클릭하면 t0 / t1 / t2 외형 미리보기로 이동합니다.</gray>",
                        "<yellow>▶ 클릭: 에고 무기 도감 열기</yellow>"),
                false, -1, false, Map.of()));
        inventory.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<gray>닫기</gray>",
                List.of("<dark_gray>대장장이 창을 닫습니다.</dark_gray>"), false, -1, false, Map.of()));
    }

    /** 0.12.2: GUI 아이콘에 item_model 키를 적용합니다 (리소스팩 미적용 시에는 바닐라 그림 그대로). */
    private static ItemStack applyItemModel(ItemStack stack, String modelKey) {
        if (stack == null || modelKey == null || modelKey.isBlank()) {
            return stack;
        }
        NamespacedKey key = NamespacedKey.fromString(modelKey.trim());
        ItemMeta meta = stack.getItemMeta();
        if (key != null && meta != null) {
            meta.setItemModel(key);
            stack.setItemMeta(meta);
        }
        return stack;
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
        return slot == SLOT_OP_MATERIAL || slot == SLOT_OP_FRAGMENT || slot == SLOT_OP_STONE
                || opEgoIdForSlot(slot) != null;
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
                ok = ego.grantOpTestItem(player, EgoItemFactory.ITEM_MATERIAL, null, false, amount);
            } else if (slot == SLOT_OP_FRAGMENT) {
                ok = ego.grantOpTestItem(player, EgoItemFactory.ITEM_FRAGMENT, null, false, amount);
            } else if (slot == SLOT_OP_STONE) {
                ok = ego.grantOpTestItem(player, EgoItemFactory.ITEM_STONE, null, false, amount);
            } else {
                String egoId = opEgoIdForSlot(slot);
                ok = ego.grantOpTestItem(player, null, egoId, true, 1);
            }
            fillInventory(player, inventory);
            return ok;
        }
        if (slot == SLOT_TICKET) {
            boolean ok = ego.buyTowerTicket(player);
            fillInventory(player, inventory);
            return ok;
        }
        String craftEgoId = craftEgoIdForSlot(slot);
        if (craftEgoId != null) {
            boolean ok = ego.craftWeapon(player, craftEgoId);
            fillInventory(player, inventory);
            return ok;
        }
        if (slot == SLOT_EXCHANGE) {
            boolean ok = ego.exchangeStone(player);
            fillInventory(player, inventory);
            return ok;
        }
        if (slot == SLOT_CODEX) {
            // 0.13.0: 에고 무기 도감 GUI 로 이동
            if (plugin.egoCodexGui() != null) {
                plugin.egoCodexGui().open(player);
                return true;
            }
            return false;
        }
        if (slot == SLOT_LEGENDARY_ARMOR) {
            // 0.15.0: 🛡️ 전설 방어구 공방 GUI 로 이동
            if (plugin.legendaryArmorGui() != null) {
                plugin.legendaryArmorGui().open(player);
                return true;
            }
            return false;
        }
        if (slot == SLOT_CLOSE) {
            player.closeInventory();
            return true;
        }
        return false;
    }
}
