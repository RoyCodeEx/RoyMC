package com.roy.royrpg.ego;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.ItemUtil;
import com.roy.roycore.zone.ZoneService;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.armor.ArmorItemFactory;
import com.roy.royrpg.armor.ArmorSlot;
import com.roy.royrpg.armor.LegendaryArmorService;
import com.roy.royrpg.armor.LegendaryArmorSet;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.mob.RoyMobHook;
import com.roy.royrpg.tower.TowerItemFactory;
import com.roy.royrpg.trader.FrontierTraderService;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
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
 * 0.13.0 → 0.14.0 OP 전용 원클릭 테스트 패널 (/royrpg test · OP 또는 royrpg.admin).
 *
 * <pre>
 *  [4] 안내
 *  [10..14] 에고 무기 5종 0강 즉시 지급 (tier0 아이콘)
 *  [19..23] 에고 무기 5종 5강 즉시 지급 (tier2 아이콘)
 *  [28] 에고 스킬 쿨타임 즉시 초기화   [30] 각성석 10개   [32] 에고 재료 10개   [34] 무한의 탑 입장권 5장
 *  [36] 🎟 에고 무기 선택 교환권 1장 지급 (0.14.0)
 *  [38] 현재 월드 낮/밤 전환          [40] 맑음/비 전환   [42] 내 구역 경계 미리보기 (RoyCore 연동)
 *  [44] 👹 보스 테스트(소환/제거) → 27칸 서브페이지 (0.14.0 · RoyMob 연동)
 *  [46] 🛡️ 전설 방어구 테스트 서브페이지 (0.15.0)
 *  [48] ✦ 유랑 상인 소환 / 제거 토글 (0.15.3)
 *  [49] 닫기
 * </pre>
 *
 * <p>보스 서브페이지(27칸): [10..13] ignis · gigantos · ragnar · nivea 즉시 소환 · [15] 활성 보스 일괄 제거 ·
 * [18] 돌아가기 · [22] 닫기. RoyMob 미설치 시 안내 메시지만 보냅니다.</p>
 */
public final class EgoTestPanelGui implements Listener {
    public static final int SIZE = 54;
    public static final int SLOT_INFO = 4;
    /** 에고 무기 5종 0강 지급 — EgoWeapon.values() 순서 (적염도·천뢰부·빙월궁·진천·갓이터). */
    public static final int[] SLOT_WEAPON_0 = {10, 11, 12, 13, 14};
    /** 에고 무기 5종 5강 지급 — EgoWeapon.values() 순서. */
    public static final int[] SLOT_WEAPON_5 = {19, 20, 21, 22, 23};
    public static final int SLOT_COOLDOWN_RESET = 28;
    public static final int SLOT_STONE_10 = 30;
    public static final int SLOT_MATERIAL_10 = 32;
    public static final int SLOT_TICKET_5 = 34;
    /** 0.14.0: 에고 무기 선택 교환권 1장 지급. */
    public static final int SLOT_SELECT_TICKET = 36;
    public static final int SLOT_TIME_TOGGLE = 38;
    public static final int SLOT_WEATHER_TOGGLE = 40;
    public static final int SLOT_ZONE_PREVIEW = 42;
    /** 0.14.0: 👹 보스 테스트(소환/제거) 서브페이지 열기. */
    public static final int SLOT_BOSS_TEST = 44;
    /** 0.15.0: 🛡️ 전설 방어구 테스트 서브페이지 열기 (비어 있던 46번 칸). */
    public static final int SLOT_ARMOR_TEST = 46;
    /** 0.15.3: ✦ 유랑 상인 소환 / 제거 (비어 있던 48번 칸). */
    public static final int SLOT_TRADER_TEST = 48;
    public static final int SLOT_CLOSE = 49;

    // 0.14.0 → 0.14.4 보스 서브페이지 (0.14.4: 36칸 — 진(眞) 보스 4종 버튼 추가)
    public static final int BOSS_SIZE = 36;
    public static final int SLOT_BOSS_INFO = 4;
    /** 보스 4종 슬롯 — ignis · gigantos · ragnar · nivea (BossType 순서). */
    public static final int[] SLOT_BOSSES = {10, 11, 12, 13};
    /** 0.14.4: 진(眞) 보스 4종 슬롯 — ignis · gigantos · ragnar · nivea. */
    public static final int[] SLOT_TRUE_BOSSES = {19, 20, 21, 22};
    public static final int SLOT_BOSS_CLEAR = 15;
    public static final int SLOT_BOSS_BACK = 27;
    public static final int SLOT_BOSS_CLOSE = 31;
    public static final String[] BOSS_IDS = {"ignis", "gigantos", "ragnar", "nivea"};

    // 0.15.0 전설 방어구 테스트 서브페이지 (27칸)
    public static final int ARMOR_SIZE = 27;
    public static final int SLOT_ARMOR_INFO = 4;
    /** 세트 4종 풀셋(4부위) 즉시 지급 — LegendaryArmorSet.values() 순서 (flame · earth · storm · frost). */
    public static final int[] SLOT_ARMOR_SETS = {10, 11, 12, 13};
    public static final int SLOT_ARMOR_BACK = 18;
    public static final int SLOT_ARMOR_CLOSE = 22;

    /** OP 테스트 패널 지급 수량. */
    public static final int GIVE_STONES = 10;
    public static final int GIVE_MATERIALS = 10;
    public static final int GIVE_TICKETS = 5;
    public static final int GIVE_SELECT_TICKETS = 1;

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;
    private static final String SEPARATOR = "<dark_gray>──────────────</dark_gray>";
    public static final String TITLE_PLAIN = "🧪 OP 테스트 패널";
    private static final String TITLE = "<gradient:#ef4444:#f59e0b><bold>🧪 OP 테스트 패널</bold></gradient> <gray>· 원클릭 지급</gray>";

    /** OP 테스트 패널 홀더. */
    public static final class PanelHolder implements InventoryHolder {
        private Inventory inventory;

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return Objects.requireNonNull(inventory, "inventory");
        }
    }

    /** 0.15.0 전설 방어구 테스트 서브페이지 홀더. */
    public static final class ArmorPanelHolder implements InventoryHolder {
        private Inventory inventory;

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return Objects.requireNonNull(inventory, "inventory");
        }
    }

    /** 0.14.0 보스 테스트 서브페이지 홀더. */
    public static final class BossPanelHolder implements InventoryHolder {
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

    public EgoTestPanelGui(RoyRPGPlugin plugin, EgoService ego) {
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

    /** 0강/5강 슬롯에 해당하는 에고 무기 (없으면 null). */
    public static String egoIdForWeaponSlot(int slot) {
        EgoWeapon[] weapons = EgoWeapon.values();
        for (int i = 0; i < SLOT_WEAPON_0.length && i < weapons.length; i++) {
            if (SLOT_WEAPON_0[i] == slot || SLOT_WEAPON_5[i] == slot) {
                return weapons[i].id();
            }
        }
        return null;
    }

    /** 이 슬롯이 에고 무기 5강 지급 칸인지 (0강이면 false). */
    public static boolean isFiveLevelSlot(int slot) {
        for (int s : SLOT_WEAPON_5) {
            if (s == slot) {
                return true;
            }
        }
        return false;
    }

    /** 보스 서브페이지 슬롯에 해당하는 보스 ID (없으면 null). */
    public static String bossIdForSlot(int slot) {
        for (int i = 0; i < SLOT_BOSSES.length && i < BOSS_IDS.length; i++) {
            if (SLOT_BOSSES[i] == slot) {
                return BOSS_IDS[i];
            }
        }
        return null;
    }

    public Inventory createInventory(Player player) {
        PanelHolder holder = new PanelHolder();
        Inventory inventory = Bukkit.createInventory(holder, SIZE, Msg.parse(TITLE, Map.of()));
        holder.setInventory(inventory);
        fillInventory(player, inventory);
        return inventory;
    }

    /** 현재 월드 낮/밤·날씨 상태를 다시 읽어 내용을 채웁니다. */
    public void fillInventory(Player player, Inventory inventory) {
        if (inventory == null) {
            return;
        }
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        World world = player == null ? null : player.getWorld();
        inventory.setItem(SLOT_INFO, ItemUtil.create(Material.REDSTONE_TORCH, 1,
                "<gradient:#ef4444:#f59e0b><bold>🧪 OP 테스트 패널</bold></gradient>",
                List.of("<gray>버튼 한 번으로 에고 무기·재료·쿨타임·환경을 즉시 바꿔 시험합니다.</gray>",
                        "<gray>모든 버튼은 기존 서비스 메서드를 그대로 사용합니다.</gray>",
                        SEPARATOR,
                        "<gray>현재 월드: <white>" + (world == null ? "?" : world.getName()) + "</white></gray>",
                        "<gray>시간대: <white>" + (world == null ? "?" : timeLabel(world)) + "</white> · 날씨: <white>"
                                + (world == null ? "?" : weatherLabel(world)) + "</white></gray>",
                        "<gray>RoyMob 보스 연동: <white>" + (RoyMobHook.available()
                                ? "ON (활성 보스 " + RoyMobHook.activeCount() + "마리)" : "OFF") + "</white></gray>",
                        "<dark_gray>OP 또는 royrpg.admin 권한 전용</dark_gray>"),
                false, -1, false, Map.of()));

        EgoWeapon[] weapons = EgoWeapon.values();
        for (int i = 0; i < SLOT_WEAPON_0.length && i < weapons.length; i++) {
            EgoWeapon def = weapons[i];
            String egoId = def.id();
            boolean enabled = cfg().egoWeaponEnabled(egoId);
            String plain = ego.items().swordPlainName(egoId);
            int max = cfg().egoMaxLevel(egoId);

            // 0강 지급 줄
            List<String> lore0 = new ArrayList<>();
            lore0.add("<gray>" + plain + " <white>0강</white> 1자루를 즉시 지급합니다.</gray>");
            lore0.add("<gray>미귀속 상태로 인벤토리에 들어갑니다.</gray>");
            if (!enabled) {
                lore0.add("<red>이 무기는 config에서 비활성화되어 있습니다.</red>");
            } else {
                lore0.add("<gold>[OP 테스트]</gold> <yellow>▶ 클릭: 0강 지급</yellow>");
            }
            ItemStack icon0 = ItemUtil.create(cfg().egoSwordMaterial(egoId), 1,
                    cfg().egoSwordName(egoId) + " <gray>· 0강 지급</gray>", lore0, false, -1, false, Map.of());
            applyItemModel(icon0, cfg().egoItemModel(egoId, 0));
            inventory.setItem(SLOT_WEAPON_0[i], icon0);

            // 5강 지급 줄
            List<String> lore5 = new ArrayList<>();
            lore5.add("<gray>" + plain + " <white>" + max + "강</white> 1자루를 즉시 지급합니다.</gray>");
            lore5.add("<gray>최종 각성 외형(t2) · 누적 공격력 <red>+" + cfg().egoAttackBonusAt(egoId, max) + "</red></gray>");
            if (!enabled) {
                lore5.add("<red>이 무기는 config에서 비활성화되어 있습니다.</red>");
            } else {
                lore5.add("<gold>[OP 테스트]</gold> <yellow>▶ 클릭: " + max + "강 지급</yellow>");
            }
            ItemStack icon5 = ItemUtil.create(cfg().egoSwordMaterial(egoId), 1,
                    cfg().egoSwordName(egoId) + " <gold>+" + max + "</gold> <gray>· " + max + "강 지급</gray>", lore5, true, -1, false, Map.of());
            applyItemModel(icon5, cfg().egoItemModel(egoId, Math.max(0, cfg().egoModelTier(max))));
            inventory.setItem(SLOT_WEAPON_5[i], icon5);
        }

        inventory.setItem(SLOT_COOLDOWN_RESET, ItemUtil.create(Material.CLOCK, 1,
                "<aqua><bold>⏱ 에고 스킬 쿨타임 초기화</bold></aqua>",
                List.of("<gray>내 에고 스킬 쿨타임을 즉시 모두 비웁니다.</gray>",
                        "<gray>연속으로 스킬을 시험할 때 사용합니다.</gray>",
                        "<yellow>▶ 클릭: 쿨타임 초기화</yellow>"),
                false, -1, false, Map.of()));

        inventory.setItem(SLOT_STONE_10, withOpFooter(ego.items().createItem(EgoItemFactory.ITEM_STONE, GIVE_STONES),
                "<yellow>▶ 클릭: 각성석 " + GIVE_STONES + "개 지급</yellow>"));
        inventory.setItem(SLOT_MATERIAL_10, withOpFooter(ego.items().createItem(EgoItemFactory.ITEM_MATERIAL, GIVE_MATERIALS),
                "<yellow>▶ 클릭: 에고 재료 " + GIVE_MATERIALS + "개 지급</yellow>"));
        ItemStack ticketIcon = new ItemStack(TowerItemFactory.TICKET_MATERIAL, GIVE_TICKETS);
        ItemMeta ticketMeta = ticketIcon.getItemMeta();
        if (ticketMeta != null) {
            ticketMeta.displayName(Msg.parse(TowerItemFactory.TICKET_NAME, Map.of()));
            List<String> ticketLore = new ArrayList<>(TowerItemFactory.TICKET_LORE);
            ticketLore.add(SEPARATOR);
            ticketLore.add("<gold>[OP 테스트]</gold>");
            ticketLore.add("<yellow>▶ 클릭: 무한의 탑 입장권 " + GIVE_TICKETS + "장 지급</yellow>");
            List<net.kyori.adventure.text.Component> loreComponents = new ArrayList<>();
            for (String line : ticketLore) {
                loreComponents.add(Msg.parse(line, Map.of()));
            }
            ticketMeta.lore(loreComponents);
            ticketIcon.setItemMeta(ticketMeta);
        }
        inventory.setItem(SLOT_TICKET_5, ticketIcon);

        // 0.14.0: 에고 무기 선택 교환권 1장 지급
        inventory.setItem(SLOT_SELECT_TICKET, withOpFooter(
                ego.items().createItem(EgoItemFactory.ITEM_SELECT_TICKET, GIVE_SELECT_TICKETS),
                "<yellow>▶ 클릭: " + Msg.plain(Msg.parse(cfg().egoItemName(EgoItemFactory.ITEM_SELECT_TICKET), Map.of())) + " "
                        + GIVE_SELECT_TICKETS + "장 지급</yellow>"));

        boolean day = world != null && isDay(world);
        inventory.setItem(SLOT_TIME_TOGGLE, ItemUtil.create(day ? Material.SUNFLOWER : Material.CLOCK, 1,
                "<gold><bold>🌗 낮 / 밤 전환</bold></gold>",
                List.of("<gray>현재 월드: <white>" + (world == null ? "?" : world.getName()) + "</white></gray>",
                        "<gray>지금 시간대: <white>" + (world == null ? "?" : timeLabel(world)) + "</white></gray>",
                        "<yellow>▶ 클릭: " + (day ? "밤" : "낮") + "(으)로 전환</yellow>"),
                false, -1, false, Map.of()));

        boolean storm = world != null && world.hasStorm();
        inventory.setItem(SLOT_WEATHER_TOGGLE, ItemUtil.create(storm ? Material.LIGHTNING_ROD : Material.SUNFLOWER, 1,
                "<aqua><bold>🌦 맑음 / 비 전환</bold></aqua>",
                List.of("<gray>현재 월드: <white>" + (world == null ? "?" : world.getName()) + "</white></gray>",
                        "<gray>지금 날씨: <white>" + (world == null ? "?" : weatherLabel(world)) + "</white></gray>",
                        "<yellow>▶ 클릭: " + (storm ? "맑음" : "비") + "(으)로 전환</yellow>"),
                false, -1, false, Map.of()));

        boolean zoneAvailable = zoneService() != null;
        inventory.setItem(SLOT_ZONE_PREVIEW, ItemUtil.create(Material.GRASS_BLOCK, 1,
                "<green><bold>🏠 내 구역 경계 미리보기</bold></green>",
                List.of("<gray>RoyCore 개인 구역의 X·Z 4면 경계를 5초간 보여 줍니다.</gray>",
                        zoneAvailable ? "<gray>내 구역(또는 서 있는 방문 구역) 기준입니다.</gray>"
                                : "<yellow>RoyCore 구역 서비스를 사용할 수 없습니다.</yellow>",
                        zoneAvailable ? "<yellow>▶ 클릭: 경계 미리보기 (/roycore zone show)</yellow>"
                                : "<red>/roycore zone show 를 직접 실행하세요.</red>"),
                false, -1, false, Map.of()));

        // 0.14.0: 👹 보스 테스트 서브페이지 버튼
        boolean mob = RoyMobHook.available();
        List<String> bossLore = new ArrayList<>();
        bossLore.add("<gray>RoyMob 보스 4종(이그니스·기간토스·라그나르·니베아)을 즉시 소환하고</gray>");
        bossLore.add("<gray>활성 보스를 일괄 제거하는 서브페이지를 엽니다.</gray>");
        if (mob) {
            bossLore.add("<gray>현재 활성 보스: <white>" + RoyMobHook.activeCount() + "마리</white></gray>");
            bossLore.add("<gold>[OP 테스트]</gold> <yellow>▶ 클릭: 보스 테스트 열기</yellow>");
        } else {
            bossLore.add("<red>RoyMob 플러그인이 설치되어 있지 않습니다. (roy-mob 모듈 필요)</red>");
        }
        inventory.setItem(SLOT_BOSS_TEST, ItemUtil.create(Material.DRAGON_EGG, 1,
                "<gradient:#ef4444:#f59e0b><bold>👹 보스 테스트</bold></gradient> <gray>(소환/제거)</gray>",
                bossLore, mob, -1, false, Map.of()));

        // 0.15.0: 🛡️ 전설 방어구 테스트 서브페이지 버튼
        LegendaryArmorService armorSvc = plugin.legendaryArmorService();
        boolean armorOn = armorSvc != null && armorSvc.enabled();
        List<String> armorLore = new ArrayList<>();
        armorLore.add("<gray>전설 방어구 4세트(염화·거신·뇌신·설원)의 <white>풀셋 4부위</white>를 즉시 지급하는</gray>");
        armorLore.add("<gray>서브페이지를 엽니다. 세트 효과·오라·스킬 강화를 바로 시험할 수 있습니다.</gray>");
        if (armorOn) {
            armorLore.add("<gray>전설 방어구 시스템: <white>ON (4세트 x 4부위)</white></gray>");
            armorLore.add("<gold>[OP 테스트]</gold> <yellow>▶ 클릭: 전설 방어구 테스트 열기</yellow>");
        } else {
            armorLore.add("<red>전설 방어구 시스템이 config에서 비활성화되어 있습니다. (armor.enabled)</red>");
        }
        ItemStack armorBtn = ItemUtil.create(Material.NETHERITE_CHESTPLATE, 1,
                "<gradient:#fbbf24:#f97316><bold>🛡️ 전설 방어구 테스트</bold></gradient> <gray>(4세트 풀셋)</gray>",
                armorLore, armorOn, -1, false, Map.of());
        applyItemModel(armorBtn, "roymc:flame_chestplate");
        inventory.setItem(SLOT_ARMOR_TEST, armorBtn);

        // 0.15.3: ✦ 유랑 상인 소환 / 제거 토글
        FrontierTraderService traderSvc = plugin.frontierTraderService();
        FrontierTraderService.ActiveTrader activeTrader = traderSvc == null ? null : traderSvc.activeTrader();
        List<String> traderLore = new ArrayList<>();
        traderLore.add("<gray>Frontier 유랑 상인을 현재 위치 근처에 소환/제거합니다.</gray>");
        traderLore.add("<gray>이미 떠 있으면 제거합니다. (OP 테스트 · 월드 무관 강제)</gray>");
        if (activeTrader != null) {
            Location tl = activeTrader.location();
            traderLore.add("<gray>현재 상인: <white>" + (tl == null || tl.getWorld() == null ? "?" : tl.getWorld().getName())
                    + " " + (tl == null ? "?" : tl.getBlockX() + ", " + tl.getBlockY() + ", " + tl.getBlockZ()) + "</white></gray>");
            traderLore.add("<gold>[OP 테스트]</gold> <yellow>▶ 클릭: 유랑 상인 제거</yellow>");
        } else {
            traderLore.add("<gold>[OP 테스트]</gold> <yellow>▶ 클릭: 유랑 상인 소환</yellow>");
        }
        inventory.setItem(SLOT_TRADER_TEST, ItemUtil.create(Material.WANDERING_TRADER_SPAWN_EGG, 1,
                "<gold><bold>✦ 유랑 상인 소환 / 제거</bold></gold>", traderLore, activeTrader != null, -1, false, Map.of()));

        inventory.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<gray>닫기</gray>",
                List.of("<dark_gray>OP 테스트 패널을 닫습니다.</dark_gray>"), false, -1, false, Map.of()));
    }

    // ------------------------------------------------------------------
    // 0.15.0 전설 방어구 테스트 서브페이지 (27칸)
    // ------------------------------------------------------------------

    public Inventory createArmorInventory(Player player) {
        ArmorPanelHolder holder = new ArmorPanelHolder();
        Inventory inventory = Bukkit.createInventory(holder, ARMOR_SIZE, Msg.parse(
                Msg.template(plugin, "test-armor-title", "<gradient:#fbbf24:#f97316><bold>🛡️ 전설 방어구 테스트</bold></gradient> <gray>· 4세트 풀셋 지급</gray>"),
                Map.of()));
        holder.setInventory(inventory);
        fillArmorInventory(player, inventory);
        return inventory;
    }

    public void fillArmorInventory(Player player, Inventory inventory) {
        if (inventory == null) {
            return;
        }
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < ARMOR_SIZE; i++) {
            inventory.setItem(i, filler);
        }
        LegendaryArmorService armorSvc = plugin.legendaryArmorService();
        boolean armorOn = armorSvc != null && armorSvc.enabled();
        inventory.setItem(SLOT_ARMOR_INFO, ItemUtil.create(Material.NETHERITE_CHESTPLATE, 1,
                "<gradient:#fbbf24:#f97316><bold>🛡️ 전설 방어구 테스트</bold></gradient>",
                List.of("<gray>세트를 클릭하면 그 세트의 <white>투구 · 흉갑 · 레깅스 · 부츠</white> 4부위를</gray>",
                        "<gray>한 번에 지급합니다. (네더라이트와 동일 스탯 · 4세트 풀셋 오라 발동)</gray>",
                        "<dark_gray>2세트 / 3세트 효과도 부위를 일부만 벗겨 바로 확인할 수 있습니다.</dark_gray>",
                        armorOn ? "<gold>[OP 테스트]</gold> <yellow>▶ 세트 아이콘 클릭: 풀셋 즉시 지급</yellow>"
                                : "<red>전설 방어구 시스템이 비활성화되어 있습니다. (armor.enabled)</red>"),
                false, -1, false, Map.of()));
        if (armorOn) {
            LegendaryArmorSet[] sets = LegendaryArmorSet.values();
            for (int i = 0; i < SLOT_ARMOR_SETS.length && i < sets.length; i++) {
                LegendaryArmorSet set = sets[i];
                ItemStack icon = ItemUtil.create(Material.NETHERITE_HELMET, 1,
                        set.displayNameMini() + " <gray>· 풀셋 지급</gray>",
                        List.of("<gray>2세트: <aqua>" + set.twoSetBonus() + "</aqua></gray>",
                                "<gray>3세트: <aqua>" + set.threeSetBonus() + "</aqua></gray>",
                                "<gold>4세트: <yellow>" + set.fourSetBonus() + "</yellow></gold>",
                                "<gray>4세트 풀셋 오라: <white>전용 파티클</white></gray>",
                                "<gray>짝꿍 에고 무기: <white>" + armorSvc.items().linkedEgoPlainName(set) + "</white></gray>",
                                "<dark_gray>──────────────</dark_gray>",
                                "<gold>[OP 테스트]</gold> <yellow>▶ 클릭: " + set.displayName() + " 풀셋(4부위) 즉시 지급</yellow>"),
                        true, -1, false, Map.of());
                applyItemModel(icon, ArmorItemFactory.itemModelKey(set, ArmorSlot.HELMET));
                inventory.setItem(SLOT_ARMOR_SETS[i], icon);
            }
        }
        inventory.setItem(SLOT_ARMOR_BACK, ItemUtil.create(Material.ARROW, 1,
                Msg.template(plugin, "test-armor-back", "<gray>◀ OP 테스트 패널로 돌아가기</gray>"), List.of(), false, -1, false, Map.of()));
        inventory.setItem(SLOT_ARMOR_CLOSE, ItemUtil.create(Material.BARRIER, 1,
                Msg.template(plugin, "test-armor-close", "<gray>닫기</gray>"), List.of(), false, -1, false, Map.of()));
    }

    /** 전설 방어구 테스트 서브페이지 슬롯 → 세트 (없으면 null). */
    public static LegendaryArmorSet armorSetForSlot(int slot) {
        LegendaryArmorSet[] sets = LegendaryArmorSet.values();
        for (int i = 0; i < SLOT_ARMOR_SETS.length && i < sets.length; i++) {
            if (SLOT_ARMOR_SETS[i] == slot) {
                return sets[i];
            }
        }
        return null;
    }

    /** 0.15.0: 세트 풀셋(4부위) 즉시 지급 — OP 테스트 전용. */
    public boolean grantLegendaryArmorFullSet(Player player, LegendaryArmorSet set) {
        if (player == null || set == null) {
            return false;
        }
        LegendaryArmorService armorSvc = plugin.legendaryArmorService();
        if (armorSvc == null || !armorSvc.enabled()) {
            Msg.send(player, plugin, "armor-disabled", Map.of());
            return false;
        }
        List<ItemStack> pieces = new ArrayList<>();
        for (ArmorSlot slot : ArmorSlot.values()) {
            pieces.add(armorSvc.items().create(set, slot));
        }
        if (ego != null) {
            ego.giveToPlayer(player, pieces);
        } else {
            player.getInventory().addItem(pieces.toArray(new ItemStack[0]));
        }
        Msg.send(player, plugin, "test-armor-given", Map.of("set", set.displayName(),
                "count", String.valueOf(pieces.size()), "item", set.displayName()));
        try {
            player.playSound(player.getLocation(), org.bukkit.Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1.0f, 1.1f);
        } catch (RuntimeException ignored) {
            // 무시
        }
        return true;
    }

    /** 0.15.0: 전설 방어구 테스트 서브페이지 클릭 처리 (자동 검증에서 직접 호출 가능). */
    public boolean handleArmorClick(Player player, Inventory inventory, int slot) {
        if (player == null || inventory == null) {
            return false;
        }
        if (!player.isOp() && !player.hasPermission("royrpg.admin")) {
            Msg.send(player, plugin, "no-permission", Map.of());
            return false;
        }
        if (slot == SLOT_ARMOR_CLOSE) {
            player.closeInventory();
            return true;
        }
        if (slot == SLOT_ARMOR_BACK) {
            player.openInventory(createInventory(player));
            return true;
        }
        LegendaryArmorSet set = armorSetForSlot(slot);
        if (set != null) {
            boolean ok = grantLegendaryArmorFullSet(player, set);
            fillArmorInventory(player, inventory);
            return ok;
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 0.14.0 보스 테스트 서브페이지
    // ------------------------------------------------------------------

    public Inventory createBossInventory(Player player) {
        BossPanelHolder holder = new BossPanelHolder();
        Inventory inventory = Bukkit.createInventory(holder, BOSS_SIZE, Msg.parse(
                Msg.template(plugin, "test-boss-title", "<gradient:#ef4444:#f59e0b><bold>👹 보스 테스트</bold></gradient> <gray>· 소환 / 제거</gray>"),
                Map.of()));
        holder.setInventory(inventory);
        fillBossInventory(player, inventory);
        return inventory;
    }

    public void fillBossInventory(Player player, Inventory inventory) {
        if (inventory == null) {
            return;
        }
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < BOSS_SIZE; i++) {
            inventory.setItem(i, filler);
        }
        boolean mob = RoyMobHook.available();
        inventory.setItem(SLOT_BOSS_INFO, ItemUtil.create(Material.WITHER_SKELETON_SKULL, 1,
                "<gradient:#ef4444:#f59e0b><bold>👹 보스 테스트</bold></gradient>",
                List.of(Msg.template(plugin, "test-boss-info",
                                "<gray>RoyMob 보스 4종을 즉시 소환해 패턴·보스바를 시험합니다.</gray>"),
                        "<gray>동급 기본 스펙 · 지형 파괴/화재 OFF · 최종 페이즈 HP 30% 이하</gray>",
                        "<dark_purple>0.14.4: 아래 보라색 진(眞) 보스 버튼 — HP 1024 · 공격력 24 · 방어 14 · 확정 [에고] 무기 0강</dark_purple>",
                        "<gray>활성 보스: <white>" + RoyMobHook.activeCount() + "마리</white></gray>",
                        mob ? "<gold>[OP 테스트]</gold> <yellow>▶ 보스 아이콘 클릭: 즉시 소환</yellow>"
                                : "<red>RoyMob 플러그인이 설치되어 있지 않습니다.</red>"),
                false, -1, false, Map.of()));
        if (mob) {
            for (int i = 0; i < SLOT_BOSSES.length && i < BOSS_IDS.length; i++) {
                String bossId = BOSS_IDS[i];
                String bossName = RoyMobHook.bossPlainName(bossId);
                ItemStack icon = RoyMobHook.createMaterial(bossId, 1);
                if (icon == null) {
                    icon = ItemUtil.create(Material.REDSTONE_TORCH, 1, bossName, List.of(), false, -1, false, Map.of());
                } else {
                    icon = icon.clone();
                }
                ItemMeta meta = icon.getItemMeta();
                if (meta != null) {
                    List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                    lore.add(Msg.parse("<gray>전용 재료: <white>" + RoyMobHook.materialPlainName(bossId) + "</white></gray>", Map.of()));
                    lore.add(Msg.parse("<dark_gray>──────────────</dark_gray>", Map.of()));
                    lore.add(Msg.parse("<gold>[OP 테스트]</gold> <yellow>▶ 클릭: 즉시 소환</yellow>", Map.of()));
                    meta.displayName(Msg.parse(bossName, Map.of()));
                    meta.lore(lore);
                    icon.setItemMeta(meta);
                }
                inventory.setItem(SLOT_BOSSES[i], icon);
            }
            // 0.14.4: 진(眞) 보스 4종 즉시 소환 버튼 (RoyMob 0.3.0+ — 구버전 RoyMob 이면 소환 실패 안내)
            for (int i = 0; i < SLOT_TRUE_BOSSES.length && i < BOSS_IDS.length; i++) {
                String bossId = BOSS_IDS[i];
                String plain = RoyMobHook.trueBossPlainName(bossId);
                if (plain == null || plain.isBlank()) {
                    plain = RoyMobHook.bossPlainName(bossId);
                }
                ItemStack icon = RoyMobHook.createMaterial(bossId, 1);
                if (icon == null) {
                    icon = ItemUtil.create(Material.REDSTONE_TORCH, 1, plain, List.of(), false, -1, false, Map.of());
                } else {
                    icon = icon.clone();
                }
                ItemMeta meta = icon.getItemMeta();
                if (meta != null) {
                    List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                    lore.add(Msg.parse("<dark_purple>💜 진(眞) 보스 — 일반 보스보다 훨씬 강력합니다.</dark_purple>", Map.of()));
                    lore.add(Msg.parse("<gray>HP 1024 · 공격력 24 · 방어 14 · 패턴 더 잗고 강함 · 보라 보스바/발광/빛기둥 · 2배 오라</gray>", Map.of()));
                    lore.add(Msg.parse("<gray>확정 드랍: <white>" + RoyMobHook.materialPlainName(bossId) + "</white> + <light_purple>0강 에고 무기</light_purple></gray>", Map.of()));
                    lore.add(Msg.parse("<dark_gray>──────────────</dark_gray>", Map.of()));
                    lore.add(Msg.parse("<gold>[OP 테스트]</gold> <light_purple>▶ 클릭: 진(眞) 보스 즉시 소환</light_purple>", Map.of()));
                    meta.displayName(Msg.parse(plain, Map.of()));
                    meta.lore(lore);
                    icon.setItemMeta(meta);
                }
                inventory.setItem(SLOT_TRUE_BOSSES[i], icon);
            }
        }
        inventory.setItem(SLOT_BOSS_CLEAR, ItemUtil.create(Material.TNT, 1,
                "<red><bold>🗑 활성 보스 일괄 제거</bold></red>",
                List.of("<gray>활성 보스 <white>" + RoyMobHook.activeCount() + "마리</white>를 모두 제거합니다.</gray>",
                        mob ? "<yellow>▶ 클릭: 일괄 제거</yellow>"
                                : "<red>RoyMob 플러그인이 설치되어 있지 않습니다.</red>"),
                false, -1, false, Map.of()));
        inventory.setItem(SLOT_BOSS_BACK, ItemUtil.create(Material.ARROW, 1,
                Msg.template(plugin, "test-boss-back", "<gray>◀ OP 테스트 패널로 돌아가기</gray>"), List.of(), false, -1, false, Map.of()));
        inventory.setItem(SLOT_BOSS_CLOSE, ItemUtil.create(Material.BARRIER, 1,
                Msg.template(plugin, "test-boss-close", "<gray>닫기</gray>"), List.of(), false, -1, false, Map.of()));
    }

    /** 플레이어 앞 소환 좌표 (바라보는 블록이 있으면 그 위, 없으면 앞 8블록). */
    public static Location bossSpawnLocation(Player player) {
        Location base = player.getLocation().clone();
        Block target = null;
        try {
            target = player.getTargetBlockExact(12);
        } catch (RuntimeException ignored) {
            target = null;
        }
        if (target != null) {
            return target.getLocation().add(0, 1, 0);
        }
        return base.add(base.getDirection().setY(0).normalize().multiply(8));
    }

    private static ZoneService zoneService() {
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        return core == null ? null : core.getZoneService();
    }

    /** 현재 월드 시각이 낮인지 — 0~12000(해) / 13000~23000(밤) 구분. */
    public static boolean isDay(World world) {
        long t = Math.floorMod(world.getTime(), 24000L);
        return t < 12000L;
    }

    public static String timeLabel(World world) {
        long t = Math.floorMod(world.getTime(), 24000L);
        if (t < 6000L) {
            return "낮(아침)";
        }
        if (t < 12000L) {
            return "낮(오후)";
        }
        if (t < 13000L) {
            return "해질녘";
        }
        return "밤";
    }

    public static String weatherLabel(World world) {
        if (world.isThundering()) {
            return "천둥번개";
        }
        return world.hasStorm() ? "비" : "맑음";
    }

    private static ItemStack withOpFooter(ItemStack base, String actionLine) {
        ItemStack stack = base.clone();
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
            if (meta.lore() != null) {
                lore.addAll(meta.lore());
            }
            lore.add(Msg.parse(SEPARATOR, Map.of()));
            lore.add(Msg.parse("<gold>[OP 테스트]</gold>", Map.of()));
            lore.add(Msg.parse(actionLine, Map.of()));
            meta.lore(lore);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static void applyItemModel(ItemStack stack, String modelKey) {
        if (stack == null || modelKey == null || modelKey.isBlank()) {
            return;
        }
        org.bukkit.NamespacedKey key = org.bukkit.NamespacedKey.fromString(modelKey.trim());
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
        if (top.getHolder() instanceof ArmorPanelHolder) {
            event.setCancelled(true);
            if (event.getWhoClicked() instanceof Player player) {
                handleArmorClick(player, top, event.getRawSlot());
            }
            return;
        }
        if (top.getHolder() instanceof BossPanelHolder) {
            event.setCancelled(true);
            if (event.getWhoClicked() instanceof Player player) {
                handleBossClick(player, top, event.getRawSlot());
            }
            return;
        }
        if (!(top.getHolder() instanceof PanelHolder)) {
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
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (holder instanceof PanelHolder || holder instanceof BossPanelHolder || holder instanceof ArmorPanelHolder) {
            event.setCancelled(true);
        }
    }

    /** 슬롯 클릭 처리 (자동 검증에서 직접 호출 가능). */
    public boolean handleClick(Player player, Inventory inventory, int slot) {
        if (player == null || inventory == null) {
            return false;
        }
        // 서버단 권한 재검증 — OP 또는 royrpg.admin 만 허용
        if (!player.isOp() && !player.hasPermission("royrpg.admin")) {
            Msg.send(player, plugin, "no-permission", Map.of());
            return false;
        }
        if (slot == SLOT_CLOSE) {
            player.closeInventory();
            return true;
        }
        String weaponId = egoIdForWeaponSlot(slot);
        if (weaponId != null) {
            if (!cfg().egoWeaponEnabled(weaponId)) {
                Msg.send(player, plugin, "ego-disabled", Map.of());
                return false;
            }
            int level = isFiveLevelSlot(slot) ? cfg().egoMaxLevel(weaponId) : 0;
            boolean ok = ego.grantOpTestItem(player, null, weaponId, true, 1, level);
            fillInventory(player, inventory);
            return ok;
        }
        if (slot == SLOT_COOLDOWN_RESET) {
            plugin.skillCooldowns().clearPlayer(player.getUniqueId());
            Msg.send(player, plugin, "test-cooldown-reset", Map.of());
            return true;
        }
        if (slot == SLOT_STONE_10) {
            boolean ok = ego.grantOpTestItem(player, EgoItemFactory.ITEM_STONE, null, false, GIVE_STONES);
            fillInventory(player, inventory);
            return ok;
        }
        if (slot == SLOT_MATERIAL_10) {
            boolean ok = ego.grantOpTestItem(player, EgoItemFactory.ITEM_MATERIAL, null, false, GIVE_MATERIALS);
            fillInventory(player, inventory);
            return ok;
        }
        if (slot == SLOT_TICKET_5) {
            TowerItemFactory.give(plugin, player, GIVE_TICKETS, true);
            Msg.send(player, plugin, "test-ticket-given", Map.of("amount", String.valueOf(GIVE_TICKETS)));
            fillInventory(player, inventory);
            return true;
        }
        if (slot == SLOT_SELECT_TICKET) {
            // 0.14.0: 에고 무기 선택 교환권 1장 지급 (OP 테스트)
            boolean ok = ego.grantOpTestItem(player, EgoItemFactory.ITEM_SELECT_TICKET, null, false, GIVE_SELECT_TICKETS);
            fillInventory(player, inventory);
            return ok;
        }
        if (slot == SLOT_BOSS_TEST) {
            // 0.14.0: 👹 보스 테스트 서브페이지
            if (!RoyMobHook.available()) {
                Msg.send(player, plugin, "test-boss-unavailable", Map.of());
                return false;
            }
            player.openInventory(createBossInventory(player));
            return true;
        }
        if (slot == SLOT_ARMOR_TEST) {
            // 0.15.0: 🛡️ 전설 방어구 테스트 서브페이지
            LegendaryArmorService armorSvc = plugin.legendaryArmorService();
            if (armorSvc == null || !armorSvc.enabled()) {
                Msg.send(player, plugin, "armor-disabled", Map.of());
                return false;
            }
            player.openInventory(createArmorInventory(player));
            return true;
        }
        if (slot == SLOT_TRADER_TEST) {
            // 0.15.3: ✦ 유랑 상인 소환 / 제거 토글 (OP 테스트 — Frontier 밖이면 --force 상당 강제 소환)
            FrontierTraderService traderSvc = plugin.frontierTraderService();
            if (traderSvc == null) {
                Msg.send(player, plugin, "trader-unavailable", Map.of());
                return false;
            }
            if (traderSvc.activeTrader() != null) {
                boolean removed = traderSvc.despawn(true);
                Msg.send(player, plugin, removed ? "test-trader-despawned" : "trader-none", Map.of());
                fillInventory(player, inventory);
                return removed;
            }
            boolean force = !isFrontierWorld(player.getWorld());
            FrontierTraderService.SpawnResult result = traderSvc.manualSpawn(player, force);
            if (!result.success()) {
                Msg.send(player, plugin, result.status() == FrontierTraderService.SpawnStatus.NO_LOCATION
                        ? "trader-no-location" : "trader-spawn-failed", Map.of());
                return false;
            }
            Location l = result.location();
            Msg.send(player, plugin, "test-trader-spawned", Map.of(
                    "world", l == null || l.getWorld() == null ? "?" : l.getWorld().getName(),
                    "x", l == null ? "?" : String.valueOf(l.getBlockX()),
                    "y", l == null ? "?" : String.valueOf(l.getBlockY()),
                    "z", l == null ? "?" : String.valueOf(l.getBlockZ())));
            fillInventory(player, inventory);
            return true;
        }
        if (slot == SLOT_TIME_TOGGLE) {
            World world = player.getWorld();
            if (world == null) {
                return false;
            }
            boolean toNight = isDay(world);
            world.setTime(toNight ? 18000L : 1000L);
            Msg.send(player, plugin, toNight ? "test-time-night" : "test-time-day", Map.of("world", world.getName()));
            fillInventory(player, inventory);
            return true;
        }
        if (slot == SLOT_WEATHER_TOGGLE) {
            World world = player.getWorld();
            if (world == null) {
                return false;
            }
            boolean toRain = !world.hasStorm();
            if (toRain) {
                world.setStorm(true);
                world.setThundering(false);
                world.setWeatherDuration(6000);
            } else {
                world.setStorm(false);
                world.setThundering(false);
                world.setClearWeatherDuration(6000);
            }
            Msg.send(player, plugin, toRain ? "test-weather-rain" : "test-weather-clear", Map.of("world", world.getName()));
            fillInventory(player, inventory);
            return true;
        }
        if (slot == SLOT_ZONE_PREVIEW) {
            ZoneService zones = zoneService();
            if (zones == null) {
                Msg.send(player, plugin, "test-zone-unavailable", Map.of());
                return false;
            }
            zones.showBoundary(player);
            return true;
        }
        return false;
    }

    /** 0.14.0: 보스 테스트 서브페이지 클릭 처리 (자동 검증에서 직접 호출 가능). */
    public boolean handleBossClick(Player player, Inventory inventory, int slot) {
        if (player == null || inventory == null) {
            return false;
        }
        if (!player.isOp() && !player.hasPermission("royrpg.admin")) {
            Msg.send(player, plugin, "no-permission", Map.of());
            return false;
        }
        if (slot == SLOT_BOSS_CLOSE) {
            player.closeInventory();
            return true;
        }
        if (slot == SLOT_BOSS_BACK) {
            player.openInventory(createInventory(player));
            return true;
        }
        if (slot == SLOT_BOSS_CLEAR) {
            if (!RoyMobHook.available()) {
                Msg.send(player, plugin, "test-boss-unavailable", Map.of());
                return false;
            }
            int removed = RoyMobHook.clearAll();
            Msg.send(player, plugin, removed > 0 ? "test-boss-cleared" : "test-boss-clear-none",
                    Map.of("count", String.valueOf(removed)));
            fillBossInventory(player, inventory);
            return true;
        }
        String bossId = bossIdForSlot(slot);
        if (bossId != null) {
            if (!RoyMobHook.available()) {
                Msg.send(player, plugin, "test-boss-unavailable", Map.of());
                return false;
            }
            Location spot = bossSpawnLocation(player);
            java.util.UUID id = RoyMobHook.spawnBoss(bossId, spot, 1.0, "command", true);
            if (id == null) {
                Msg.send(player, plugin, "test-boss-spawn-failed",
                        Map.of("boss", RoyMobHook.bossPlainName(bossId)));
                return false;
            }
            Msg.send(player, plugin, "test-boss-spawned", Map.of(
                    "boss", RoyMobHook.bossPlainName(bossId),
                    "world", spot.getWorld() == null ? "?" : spot.getWorld().getName(),
                    "x", String.valueOf(spot.getBlockX()),
                    "y", String.valueOf(spot.getBlockY()),
                    "z", String.valueOf(spot.getBlockZ())));
            fillBossInventory(player, inventory);
            return true;
        }
        String trueBossId = trueBossIdForSlot(slot);
        if (trueBossId != null) {
            if (!RoyMobHook.available()) {
                Msg.send(player, plugin, "test-boss-unavailable", Map.of());
                return false;
            }
            Location spot = bossSpawnLocation(player);
            java.util.UUID id = RoyMobHook.spawnBoss(trueBossId, spot, 1.0, "command", true, "true");
            String display = RoyMobHook.trueBossPlainName(trueBossId);
            if (id == null) {
                Msg.send(player, plugin, "test-boss-spawn-failed", Map.of("boss", display));
                return false;
            }
            Msg.send(player, plugin, "test-boss-spawned", Map.of(
                    "boss", display,
                    "world", spot.getWorld() == null ? "?" : spot.getWorld().getName(),
                    "x", String.valueOf(spot.getBlockX()),
                    "y", String.valueOf(spot.getBlockY()),
                    "z", String.valueOf(spot.getBlockZ())));
            fillBossInventory(player, inventory);
            return true;
        }
        return false;
    }

    /** 0.14.4: 이 슬롯이 진(眞) 보스 4종 버튼이면 그 보스 ID, 아니면 null. */
    public static String trueBossIdForSlot(int slot) {
        for (int i = 0; i < SLOT_TRUE_BOSSES.length && i < BOSS_IDS.length; i++) {
            if (SLOT_TRUE_BOSSES[i] == slot) {
                return BOSS_IDS[i];
            }
        }
        return null;
    }

    /** 0.15.3: 이 월드가 Frontier 월드인지 (RoyCore 판정 재사용). */
    private boolean isFrontierWorld(World world) {
        if (world == null) {
            return false;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        return core != null && core.isFrontierWorld(world);
    }
}
