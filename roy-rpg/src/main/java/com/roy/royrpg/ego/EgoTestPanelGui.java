package com.roy.royrpg.ego;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.ItemUtil;
import com.roy.roycore.zone.ZoneService;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.tower.TowerItemFactory;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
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
 * 0.13.0 OP 전용 원클릭 테스트 패널 (/royrpg test · OP 또는 royrpg.admin).
 *
 * <pre>
 *  [4] 안내
 *  [10..14] 에고 무기 5종 0강 즉시 지급 (tier0 아이콘)
 *  [19..23] 에고 무기 5종 5강 즉시 지급 (tier2 아이콘)
 *  [28] 에고 스킬 쿨타임 즉시 초기화   [30] 각성석 10개   [32] 에고 재료 10개   [34] 무한의 탑 입장권 5장
 *  [38] 현재 월드 낮/밤 전환          [40] 맑음/비 전환   [42] 내 구역 경계 미리보기 (RoyCore 연동)
 *  [49] 닫기
 * </pre>
 *
 * <p>모든 버튼은 기존 서비스 메서드({@link EgoService#grantOpTestItem}, {@link TowerItemFactory#give},
 * {@link com.roy.royrpg.skill.SkillCooldownService#clearPlayer}, RoyCore {@link ZoneService#showBoundary})를
 * 그대로 재사용하며, 서버단에서 한 번 더 OP 권한을 검증합니다.</p>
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
    public static final int SLOT_TIME_TOGGLE = 38;
    public static final int SLOT_WEATHER_TOGGLE = 40;
    public static final int SLOT_ZONE_PREVIEW = 42;
    public static final int SLOT_CLOSE = 49;

    /** OP 테스트 패널 지급 수량. */
    public static final int GIVE_STONES = 10;
    public static final int GIVE_MATERIALS = 10;
    public static final int GIVE_TICKETS = 5;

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

        inventory.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<gray>닫기</gray>",
                List.of("<dark_gray>OP 테스트 패널을 닫습니다.</dark_gray>"), false, -1, false, Map.of()));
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
        if (event.getView().getTopInventory().getHolder() instanceof PanelHolder) {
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
}
