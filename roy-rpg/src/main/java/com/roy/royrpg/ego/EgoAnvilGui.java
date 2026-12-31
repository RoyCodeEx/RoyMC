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
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * 0.10.0 → 0.12.0 강화 모루 전용 GUI (27칸 · 5종 공용 제목 "🔨 강화 모루 · 에고 무기 강화").
 *
 * <pre>
 *  [4] 안내·미리보기   [11] 에고 검   [13] 각성석   [15] [강화하기]   [22] 닫기
 * </pre>
 *
 * <p>현재 단계·성공률·상승 공격력·쿨타임 감소를 미리 보여 주고, [강화하기] 클릭 시
 * {@link EgoService#enhance}로 강화를 시도합니다(성공/실패 사운드·파티클·{@code RoyEgoEnhanceEvent}).
 * 강화 입력 칸(11·13)의 아이템은 GUI를 닫을 때 플레이어 인벤토리로 돌려줍니다.</p>
 */
public final class EgoAnvilGui implements Listener {
    public static final int SIZE = 27;
    public static final int SLOT_INFO = 4;
    public static final int SLOT_SWORD = 11;
    public static final int SLOT_STONE = 13;
    public static final int SLOT_BUTTON = 15;
    public static final int SLOT_CLOSE = 22;

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;

    /** 강화 모루 GUI 홀더. */
    public static final class AnvilHolder implements InventoryHolder {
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

    public EgoAnvilGui(RoyRPGPlugin plugin, EgoService ego) {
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

    /**
     * 0.11.0: 강화 모루 제목 — 5종 공용 "🔨 강화 모루 · 에고 무기 강화".
     * (0.10.3의 "🔨 강화 모루 · [에고] 적염도"에서 변경)
     */
    public static final String TITLE_PLAIN = "🔨 강화 모루 · 에고 무기 강화";

    private String title() {
        return "<dark_red><bold>🔨 강화 모루</bold></dark_red> <gray>· 에고 무기 강화</gray>";
    }

    public Inventory createInventory(Player player) {
        AnvilHolder holder = new AnvilHolder();
        Inventory inventory = Bukkit.createInventory(holder, SIZE, Msg.parse(title(), Map.of()));
        holder.setInventory(inventory);
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        inventory.setItem(SLOT_SWORD, null);
        inventory.setItem(SLOT_STONE, null);
        inventory.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<gray>닫기</gray>",
                List.of("<dark_gray>닫으면 놓은 에고 무기와 강화 재료를 돌려받습니다.</dark_gray>"),
                false, -1, false, Map.of()));
        refreshPreview(player, inventory);
        return inventory;
    }

    // ------------------------------------------------------------------
    // 미리보기 · 버튼 아이템
    // ------------------------------------------------------------------

    public void refreshPreview(Player player, Inventory inventory) {
        if (inventory == null) {
            return;
        }
        ItemStack sword = inventory.getItem(SLOT_SWORD);
        ItemStack stone = inventory.getItem(SLOT_STONE);
        inventory.setItem(SLOT_INFO, buildInfoItem(player, sword, stone));
        inventory.setItem(SLOT_BUTTON, buildButtonItem(player, sword, stone));
    }

    private ItemStack buildInfoItem(Player player, ItemStack sword, ItemStack stone) {
        List<String> lore = new ArrayList<>();
        boolean legacy = EgoEnhanceRequirement.isLegacyMode(cfg());
        if (sword == null || !ego.items().isEgoWeapon(sword)) {
            lore.add("<gray>왼쪽 칸에 <white>에고 무기</white>를, 오른쪽 칸에 <white>강화 재료</white>를 놓으세요.</gray>");
            if (legacy) {
                lore.add("<gray>오른쪽 칸에 <white>각성석</white>을 놓으세요.</gray>");
            } else {
                lore.add("<gray><white>1~3강</white>: <white>각성석</white> 전용</gray>");
                lore.add("<gray><white>4~5강</white>: <yellow>보스 전용 재료</yellow> 전용 (해당 무기 · RoyMob 설치 시)</gray>");
                lore.add("<dark_gray>RoyMob 미설치 · 전용 보스가 없는 무기(갓이터)는 4~5강도 각성석</dark_gray>");
            }
            lore.add("<gray>성공하면 강화 단계가 1 오르고, 실패해도 단계는 내려가지 않습니다.</gray>");
            lore.add("<gray>실패 시에도 재료는 1회분 소모됩니다.</gray>");
            lore.add("<dark_gray>대상: 에고 무기 5종 모두 (어떤 에고 무기든 강화 가능)</dark_gray>");
            return ItemUtil.create(Material.BOOK, 1, "<gold><bold>🔨 에고 무기 강화</bold></gold>",
                    lore, false, -1, false, Map.of());
        }
        String egoId = ego.items().egoId(sword);
        String weaponName = ego.items().swordPlainName(egoId);
        int level = ego.items().level(sword);
        int max = cfg().egoMaxLevel(egoId);
        int attack = cfg().egoAttackBonusAt(egoId, level);
        int cdPercent = (int) Math.round((1.0 - cfg().egoCooldownMultiplier(egoId, level)) * 100.0);
        double reach = cfg().egoReachBonus(egoId);
        lore.add("<gray>강화 단계: <gold>" + level + " / " + max + "</gold></gray>");
        lore.add("<gray>추가 공격력: <red>+" + attack + "</red></gray>");
        lore.add("<gray>쿨타임 감소: <aqua>-" + cdPercent + "%</aqua></gray>");
        if (reach > 0.0) {
            lore.add("<gray>사거리: <yellow>+" + EgoItemFactory.trimNumber(reach) + "블록</yellow></gray>");
        }
        if (level < max) {
            int nextAttack = cfg().egoAttackBonusAt(egoId, level + 1);
            int nextCd = (int) Math.round((1.0 - cfg().egoCooldownMultiplier(egoId, level + 1)) * 100.0);
            double chance = cfg().egoEnhanceChance(egoId, level) * 100.0;
            EgoEnhanceRequirement.Requirement req = ego.enhanceRequirement(egoId, level);
            int have = ego.countEnhanceMaterial(player, req, egoId, stone);
            lore.add("<dark_gray>──────────────</dark_gray>");
            lore.add("<gray>다음 강화: <yellow>" + (level + 1) + "강</yellow> · 성공률 <white>"
                    + EgoItemFactory.trimNumber(Math.round(chance * 10.0) / 10.0) + "%</white></gray>");
            lore.add("<gray>추가 공격력: <red>+" + attack + " → +" + nextAttack + "</red></gray>");
            lore.add("<gray>쿨타임 감소: <aqua>-" + cdPercent + "% → -" + nextCd + "%</aqua></gray>");
            lore.add("<gold>필요 재료: " + req.plainName() + " " + req.cost() + "개</gold>");
            lore.add("<gray>보유: <white>" + have + "개</white></gray>");
            boolean slotMatches = stone != null && req.matches(ego.items(), stone, egoId);
            if (slotMatches) {
                lore.add("<gray>재료 칸: <gold>" + stone.getAmount() + "개</gold> <dark_gray>(" + req.plainName() + ")</dark_gray></gray>");
            } else if (stone == null || stone.getType().isAir()) {
                lore.add("<red>재료 칸: 비어 있음</red>");
            } else {
                lore.add("<red>재료 칸: " + req.plainName() + "이(가) 아닙니다</red>");
            }
            if (!legacy) {
                String bossMat = EgoEnhanceRequirement.bossMaterialDisplayName(cfg(), egoId);
                if (req.isBossMaterial()) {
                    lore.add("<dark_gray>4~5강 구간 · " + req.plainName() + " 전용</dark_gray>");
                } else if (bossMat.isBlank()) {
                    lore.add("<dark_gray>1~3강 각성석 · 4~5강 각성석 (전용 보스 없음)</dark_gray>");
                } else if (!EgoEnhanceRequirement.bossMaterialActive(cfg(), egoId)) {
                    lore.add("<dark_gray>1~3강 각성석 · 4~5강 " + bossMat + " (RoyMob 미설치 → 각성석)</dark_gray>");
                } else {
                    lore.add("<dark_gray>1~3강 각성석 · 4~5강 " + bossMat + "</dark_gray>");
                }
            } else if (com.roy.royrpg.mob.RoyMobHook.replaceAwakeningStone()) {
                lore.add("<dark_gray>전용 강화재료로 대체 가능 (legacy)</dark_gray>");
            }
        } else {
            lore.add("<dark_gray>──────────────</dark_gray>");
            lore.add("<gold>최대 강화 단계에 도달했습니다.</gold>");
        }
        return ItemUtil.create(Material.BOOK, 1, "<gold><bold>🔨 " + weaponName + " 강화</bold></gold>",
                lore, level > 0, -1, false, Map.of());
    }

    private ItemStack buildButtonItem(Player player, ItemStack sword, ItemStack stone) {
        List<String> lore = new ArrayList<>();
        boolean ready = false;
        if (sword == null || !ego.items().isEgoWeapon(sword)) {
            lore.add("<red>에고 무기를 왼쪽 칸에 놓으세요.</red>");
        } else {
            String egoId = ego.items().egoId(sword);
            int level = ego.items().level(sword);
            int max = cfg().egoMaxLevel(egoId);
            if (level >= max) {
                lore.add("<gold>이미 최대 강화(" + max + "강)입니다.</gold>");
            } else {
                EgoEnhanceRequirement.Requirement req = ego.enhanceRequirement(egoId, level);
                int have = ego.countEnhanceMaterial(player, req, egoId, stone);
                boolean slotMatches = stone != null && req.matches(ego.items(), stone, egoId);
                boolean hasEnough = slotMatches && stone.getAmount() >= req.cost();
                double chance = cfg().egoEnhanceChance(egoId, level) * 100.0;
                int attackBefore = cfg().egoAttackBonusAt(egoId, level);
                int attackAfter = cfg().egoAttackBonusAt(egoId, level + 1);
                int cdBefore = (int) Math.round((1.0 - cfg().egoCooldownMultiplier(egoId, level)) * 100.0);
                int cdAfter = (int) Math.round((1.0 - cfg().egoCooldownMultiplier(egoId, level + 1)) * 100.0);
                lore.add("<gray>현재: <gold>" + level + "강</gold> → <yellow>" + (level + 1) + "강</yellow></gray>");
                lore.add("<gray>성공률: <white>" + EgoItemFactory.trimNumber(Math.round(chance * 10.0) / 10.0) + "%</white></gray>");
                lore.add("<gray>공격력 보너스: <red>+" + cfg().egoEnhanceStepBonus(egoId, level)
                        + "</red> <dark_gray>(누적 +" + attackBefore + " → +" + attackAfter + ")</dark_gray></gray>");
                lore.add("<gray>쿨타임 감소: <aqua>-" + cdBefore + "% → -" + cdAfter + "%</aqua></gray>");
                lore.add("<gray>필요 재료: <white>" + req.plainName() + " <gold>" + req.cost() + "개</gold></white></gray>");
                lore.add("<gray>보유: <white>" + have + "개</white></gray>");
                if (EgoEnhanceRequirement.isLegacyMode(cfg()) && com.roy.royrpg.mob.RoyMobHook.replaceAwakeningStone()) {
                    lore.add("<dark_gray>전용 강화재료로 대체 가능</dark_gray>");
                }
                lore.add("<gray>" + req.plainName() + " " + req.cost() + "개 소모 · 실패 시 단계 유지</gray>");
                if (hasEnough) {
                    lore.add("<yellow>▶ 클릭해서 강화하기</yellow>");
                    ready = true;
                } else if (stone != null && !stone.getType().isAir() && !slotMatches) {
                    lore.add("<red>이 단계에는 " + req.plainName() + "이(가) 필요합니다.</red>");
                } else {
                    lore.add("<red>" + req.plainName() + "이(가) 부족합니다. (" + req.cost() + "개 필요 · 보유 " + have + "개)</red>");
                }
            }
        }
        return ItemUtil.create(Material.ANVIL, 1, "<gold><bold>🔨 강화하기</bold></gold>",
                lore, ready, -1, false, Map.of());
    }

    // ------------------------------------------------------------------
    // 강화 실행
    // ------------------------------------------------------------------

    /** [강화하기] 처리 (이벤트·테스트 공용). */
    public boolean attempt(Player player, Inventory inventory) {
        return attempt(player, inventory, null);
    }

    /** 테스트에서 roll을 고정해 성공/실패를 결정론적으로 검증할 때 사용. */
    public boolean attempt(Player player, Inventory inventory, java.util.function.DoubleSupplier roll) {
        if (player == null || inventory == null) {
            return false;
        }
        ItemStack sword = inventory.getItem(SLOT_SWORD);
        ItemStack stone = inventory.getItem(SLOT_STONE);
        if (sword == null || !ego.items().isEgoWeapon(sword)) {
            Msg.send(player, plugin, "ego-enhance-need-sword", Map.of());
            refreshPreview(player, inventory);
            return false;
        }
        EgoService.EnhanceResult result = roll == null
                ? ego.enhance(player, sword, stone)
                : ego.enhance(player, sword, stone, roll);
        inventory.setItem(SLOT_SWORD, sword.getAmount() > 0 ? sword : null);
        if (stone != null) {
            inventory.setItem(SLOT_STONE, stone.getAmount() > 0 ? stone : null);
        }
        refreshPreview(player, inventory);
        return result.ok();
    }

    /** 입력 칸 검증 — 에고 검이 아닌 아이템·이번 단계에 필요 없는 재료는 돌려줍니다. */
    public void validateInputs(Player player, Inventory inventory) {
        if (inventory == null) {
            return;
        }
        ItemStack swordSlot = inventory.getItem(SLOT_SWORD);
        if (swordSlot != null && !swordSlot.getType().isAir() && !ego.items().isEgoWeapon(swordSlot)) {
            inventory.setItem(SLOT_SWORD, null);
            ego.giveToPlayer(player, List.of(swordSlot));
            Msg.send(player, plugin, "ego-enhance-need-sword", Map.of());
        }
        ItemStack stoneSlot = inventory.getItem(SLOT_STONE);
        if (stoneSlot == null || stoneSlot.getType().isAir()) {
            refreshPreview(player, inventory);
            return;
        }
        ItemStack swordForCost = inventory.getItem(SLOT_SWORD);
        String costEgoId = swordForCost != null && ego.items().isEgoWeapon(swordForCost)
                ? ego.items().egoId(swordForCost) : null;
        boolean legacy = EgoEnhanceRequirement.isLegacyMode(cfg());
        boolean accepted;
        String rejectKey = null;
        Map<String, String> rejectParams = Map.of();
        if (costEgoId == null) {
            // 0.14.1: 무기가 아직 없으면 각성석·보스 전용 재료 후보를 일단 허용 (무기를 놓으면 다음 틱에 다시 검증)
            accepted = ego.items().isEgoItemType(stoneSlot, EgoItemFactory.ITEM_STONE)
                    || com.roy.royrpg.mob.RoyMobHook.isMaterial(stoneSlot);
        } else {
            int level = ego.items().level(swordForCost);
            int max = cfg().egoMaxLevel(costEgoId);
            if (level >= max) {
                accepted = ego.items().isEgoItemType(stoneSlot, EgoItemFactory.ITEM_STONE)
                        || com.roy.royrpg.mob.RoyMobHook.isMaterial(stoneSlot);
            } else {
                EgoEnhanceRequirement.Requirement req = ego.enhanceRequirement(costEgoId, level);
                accepted = req.matches(ego.items(), stoneSlot, costEgoId);
                if (!accepted) {
                    int have = ego.countEnhanceMaterial(player, req, costEgoId, stoneSlot);
                    if (req.isBossMaterial()) {
                        rejectKey = "ego-enhance-wrong-material";
                        rejectParams = Map.of("material", req.plainName(),
                                "cost", String.valueOf(req.cost()), "have", String.valueOf(have));
                    } else if (!legacy) {
                        String bossMat = EgoEnhanceRequirement.bossMaterialDisplayName(cfg(), costEgoId);
                        rejectKey = "ego-enhance-wrong-stone-tier";
                        rejectParams = Map.of("hint", bossMat.isBlank()
                                ? "이 무기는 4~5강도 각성석입니다."
                                : "4~5강부터는 " + bossMat + " " + req.cost() + "개가 필요합니다.");
                    }
                }
            }
        }
        if (!accepted) {
            inventory.setItem(SLOT_STONE, null);
            ego.giveToPlayer(player, List.of(stoneSlot));
            if (rejectKey != null) {
                Msg.send(player, plugin, rejectKey, rejectParams);
            } else {
                Msg.send(player, plugin, "ego-enhance-need-stone", Map.of("cost",
                        String.valueOf(costEgoId == null ? 1 : cfg().egoEnhanceStoneCost(costEgoId))));
            }
        }
        refreshPreview(player, inventory);
    }

    private void scheduleValidate(Player player, Inventory inventory) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && inventory.getHolder() instanceof AnvilHolder) {
                validateInputs(player, inventory);
            }
        });
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof AnvilHolder)) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }
        int raw = event.getRawSlot();
        int topSize = top.getSize();
        if (raw < topSize) {
            if (raw == SLOT_BUTTON) {
                event.setCancelled(true);
                attempt(player, top);
                return;
            }
            if (raw == SLOT_CLOSE) {
                event.setCancelled(true);
                player.closeInventory();
                return;
            }
            if (raw == SLOT_SWORD || raw == SLOT_STONE) {
                // 입력 칸: 놓기/빼기 허용 → 다음 틱에 검증·미리보기 갱신
                scheduleValidate(player, top);
                return;
            }
            event.setCancelled(true); // 안내·유리판
            return;
        }
        // 플레이어 인벤토리 영역 — 쉬프트 클릭으로 입력 칸에 바로 넣기
        ClickType click = event.getClick();
        if (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) {
            event.setCancelled(true);
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType().isAir()) {
                return;
            }
            boolean moved = false;
            if (ego.items().isEgoWeapon(clicked) && isEmpty(top.getItem(SLOT_SWORD))) {
                top.setItem(SLOT_SWORD, clicked.clone());
                player.getInventory().setItem(event.getSlot(), null);
                moved = true;
            } else if (ego.items().isEgoItemType(clicked, EgoItemFactory.ITEM_STONE) && isEmpty(top.getItem(SLOT_STONE))) {
                top.setItem(SLOT_STONE, clicked.clone());
                player.getInventory().setItem(event.getSlot(), null);
                moved = true;
            } else if (isEmpty(top.getItem(SLOT_STONE)) && com.roy.royrpg.mob.RoyMobHook.isMaterial(clicked)) {
                // 0.14.1: 보스 전용 재료는 무기·단계에 맞지 않으면 다음 틱 검증(validateInputs)에서 돌려보냅니다
                top.setItem(SLOT_STONE, clicked.clone());
                player.getInventory().setItem(event.getSlot(), null);
                moved = true;
            }
            if (moved) {
                scheduleValidate(player, top);
            }
        }
    }

    private static boolean isEmpty(ItemStack stack) {
        return stack == null || stack.getType().isAir() || stack.getAmount() <= 0;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof AnvilHolder)) {
            return;
        }
        boolean touchesInput = false;
        for (int raw : event.getRawSlots()) {
            if (raw < top.getSize()) {
                if (raw == SLOT_SWORD || raw == SLOT_STONE) {
                    touchesInput = true;
                } else {
                    event.setCancelled(true);
                    return;
                }
            }
        }
        if (touchesInput && event.getWhoClicked() instanceof Player player) {
            scheduleValidate(player, top);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClose(InventoryCloseEvent event) {
        Inventory top = event.getInventory();
        if (!(top.getHolder() instanceof AnvilHolder)) {
            return;
        }
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        List<ItemStack> giveBack = new ArrayList<>();
        for (int slot : new int[]{SLOT_SWORD, SLOT_STONE}) {
            ItemStack stack = top.getItem(slot);
            if (stack != null && !stack.getType().isAir()) {
                giveBack.add(stack.clone());
                top.setItem(slot, null);
            }
        }
        if (!giveBack.isEmpty()) {
            ego.giveToPlayer(player, giveBack);
        }
    }
}
