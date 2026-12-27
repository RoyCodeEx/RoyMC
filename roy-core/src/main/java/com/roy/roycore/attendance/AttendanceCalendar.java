package com.roy.roycore.attendance;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.ItemUtil;
import com.roy.roycore.util.SoundResolver;
import com.roy.roycore.util.Text;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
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
 * 모바일게임식 1~30일 출석 달력 GUI (6줄 = 54칸).
 *
 * <ul>
 *   <li>1~30일차: 5줄 × 6칸 가운데 정렬 (각 줄 1~6번 열 사용)</li>
 *   <li>6번째 줄: 내 잔액/연속 일수/시즌 진행도 안내, 출석 상점 바로가기, 시즌 기간 안내</li>
 *   <li>오늘 칸(금색)을 클릭하면 기본 코인 + (조건을 만족하면) 마일스톤 보너스를 한 번만 지급합니다.</li>
 *   <li>놓친 날(빨간 X), 아직 안 온 날(회색)은 클릭해도 아무 일도 일어나지 않습니다.</li>
 * </ul>
 */
public final class AttendanceCalendar implements Listener {
    public static final int ROWS = 6;
    public static final int SIZE = ROWS * 9;
    public static final int DAYS_PER_CYCLE = 30;
    private static final int COLUMNS = 6;
    private static final int DAY_ROWS = 5;

    private record IconSettings(Material material, boolean glow, String name, List<String> lore, int customModelData) {
    }

    private final RoyCorePlugin plugin;
    private final AttendanceService attendanceService;

    private String title = "<dark_aqua><bold>출석 달력</bold></dark_aqua> <gray>· {cycle}시즌 {day}일차</gray>";
    private Material fillerMaterial = Material.BLACK_STAINED_GLASS_PANE;
    private String milestoneLore = "<aqua>보너스: {milestoneBonus}</aqua>";
    private int infoSlot = 45;
    private int shopSlot = 49;
    private int seasonSlot = 53;
    /** 1.4.1: onBack 콜백이 있을 때만 그리는 뒤로가기 버튼 슬롯 (하단 줄 왼쪽 빈 칸). */
    public static final int DEFAULT_BACK_SLOT = 46;
    private int backSlot = DEFAULT_BACK_SLOT;
    private static final IconSettings BACK_ICON = new IconSettings(Material.ARROW, false,
            "<yellow><bold>← 돌아가기</bold></yellow>",
            List.of("<gray>클릭하면 이전 메뉴(/roy)로 돌아갑니다</gray>"), -1);

    private IconSettings claimedIcon = new IconSettings(Material.LIME_STAINED_GLASS_PANE, true,
            "<green>제 {day}일차</green> <dark_gray>[수령 완료]</dark_gray>",
            List.of("<gray>{date}</gray>", "<green>✔ 보상을 받은 날입니다.</green>"), -1);
    private IconSettings missedIcon = new IconSettings(Material.BARRIER, false,
            "<red>제 {day}일차</red> <dark_gray>[놓침 X]</dark_gray>",
            List.of("<gray>{date}</gray>", "<red>✘ 보상을 받지 않아 지나간 날입니다.</red>"), -1);
    private IconSettings todayIcon = new IconSettings(Material.GOLD_INGOT, true,
            "<gold><bold>제 {day}일차 · 오늘의 보상</bold></gold>",
            List.of("<yellow>클릭해서 출석 보상을 받으세요!</yellow>", "<gray>기본 {dailyCoins} 코인</gray>", "<gray>{date}</gray>"), -1);
    private IconSettings upcomingIcon = new IconSettings(Material.GRAY_STAINED_GLASS_PANE, false,
            "<gray>제 {day}일차</gray>",
            List.of("<gray>{date}</gray>", "<dark_gray>아직 열리지 않은 날입니다.</dark_gray>"), -1);
    private IconSettings infoIcon = new IconSettings(Material.GOLD_NUGGET, true,
            "<gold><bold>내 출석 현황</bold></gold>",
            List.of(
                    "<gray>잔액: <gold>{balance} 코인</gold></gray>",
                    "<gray>연속 출석: <yellow>{streak}일</yellow> · 최고 <yellow>{best}일</yellow></gray>",
                    "<gray>시즌 진행: <yellow>{claimed}/30일 수령</yellow> · 놓침 <red>{missed}일</red></gray>",
                    "<dark_gray>누적 출석 {total}일</dark_gray>"
            ), -1);
    private IconSettings shopIcon = new IconSettings(Material.EMERALD, true,
            "<green><bold>출석 상점</bold></green>",
            List.of("<gray>코인으로 마을 포탈·귀환 주문서 등을 교환합니다.</gray>", "<yellow>클릭해서 열기</yellow>"), -1);
    private IconSettings seasonIcon = new IconSettings(Material.BOOK, false,
            "<aqua>시즌 {cycle} 안내</aqua>",
            List.of(
                    "<gray>기간: <white>{cycleStart} ~ {cycleEnd}</white></gray>",
                    "<gray>오늘: <yellow>{today}</yellow> · {day}일차</gray>",
                    "<dark_gray>30일이 지나면 다음 시즌 1일차로 새로 시작합니다.</dark_gray>"
            ), -1);

    public AttendanceCalendar(RoyCorePlugin plugin, AttendanceService attendanceService) {
        this.plugin = plugin;
        this.attendanceService = attendanceService;
    }

    // ------------------------------------------------------------------
    // Layout helpers (pure, testable)
    // ------------------------------------------------------------------

    /** 1~30일차가 놓이는 GUI 슬롯. 5줄 × 6칸 가운데 정렬 (열 1~6). */
    public static int slotForDay(int day) {
        if (day < 1 || day > DAYS_PER_CYCLE) {
            return -1;
        }
        int index = day - 1;
        int row = index / COLUMNS;
        int col = index % COLUMNS;
        return row * 9 + 1 + col;
    }

    /** GUI 슬롯 번호 → 1~30일차. 날짜 칸이 아니면 -1. */
    public static int dayForSlot(int slot) {
        if (slot < 0 || slot >= DAY_ROWS * 9) {
            return -1;
        }
        int row = slot / 9;
        int col = slot % 9;
        if (col < 1 || col > COLUMNS) {
            return -1;
        }
        int day = row * COLUMNS + (col - 1) + 1;
        return day <= DAYS_PER_CYCLE ? day : -1;
    }

    // ------------------------------------------------------------------
    // Settings
    // ------------------------------------------------------------------

    public void reload() {
        var cfg = plugin.configManager();
        var raw = cfg.raw();

        title = raw.getString("attendance.calendar.title",
                "<dark_aqua><bold>출석 달력</bold></dark_aqua> <gray>· {cycle}시즌 {day}일차</gray>");
        Material filler = cfg.getMaterial("attendance.calendar.filler-material", Material.BLACK_STAINED_GLASS_PANE);
        fillerMaterial = filler.isItem() && !filler.isAir() ? filler : Material.BLACK_STAINED_GLASS_PANE;
        milestoneLore = raw.getString("attendance.calendar.milestone-lore", "<aqua>보너스: {milestoneBonus}</aqua>");

        claimedIcon = readIcon(raw, "attendance.calendar.icons.claimed", claimedIcon);
        missedIcon = readIcon(raw, "attendance.calendar.icons.missed", missedIcon);
        todayIcon = readIcon(raw, "attendance.calendar.icons.today", todayIcon);
        upcomingIcon = readIcon(raw, "attendance.calendar.icons.upcoming", upcomingIcon);
        infoIcon = readIcon(raw, "attendance.calendar.info", infoIcon);
        shopIcon = readIcon(raw, "attendance.calendar.shop-button", shopIcon);
        seasonIcon = readIcon(raw, "attendance.calendar.season-info", seasonIcon);

        infoSlot = readBarSlot(raw, "attendance.calendar.info.slot", 45);
        shopSlot = readBarSlot(raw, "attendance.calendar.shop-button.slot", 49);
        seasonSlot = readBarSlot(raw, "attendance.calendar.season-info.slot", 53);
        if (shopSlot == infoSlot || shopSlot == seasonSlot) {
            plugin.getLogger().warning("출석 달력 하단 버튼 슬롯이 겹쳐 상점 버튼을 49번으로 되돌립니다.");
            shopSlot = 49;
        }
        if (seasonSlot == infoSlot || seasonSlot == shopSlot) {
            plugin.getLogger().warning("출석 달력 하단 버튼 슬롯이 겹쳐 시즌 안내를 53번으로 되돌립니다.");
            seasonSlot = 53;
        }
        backSlot = resolveBackSlot();
    }

    /** 1.4.1: 뒤로가기 버튼 슬롯 — 하단 줄(45~53)에서 기존 버튼을 피한 가장 왼쪽 빈 칸. */
    private int resolveBackSlot() {
        int start = (ROWS - 1) * 9;
        for (int s = start; s < SIZE; s++) {
            if (s != infoSlot && s != shopSlot && s != seasonSlot) {
                return s;
            }
        }
        return -1;
    }

    /** 1.4.1: 현재 설정된 뒤로가기 버튼 슬롯(없으면 -1). */
    public int backSlot() {
        return backSlot;
    }

    private int readBarSlot(ConfigurationSection raw, String path, int fallback) {
        int slot = raw.getInt(path, fallback);
        if (slot < 0 || slot >= SIZE || dayForSlot(slot) >= 0) {
            plugin.getLogger().warning("출석 달력 하단 슬롯 '" + path + "'(" + slot + ")이 올바르지 않아 " + fallback + "을 사용합니다.");
            return fallback;
        }
        return slot;
    }

    private IconSettings readIcon(ConfigurationSection raw, String path, IconSettings fallback) {
        ConfigurationSection sec = raw.getConfigurationSection(path);
        if (sec == null) {
            return fallback;
        }
        Material material = plugin.configManager().getMaterial(path + ".material", fallback.material());
        if (material == null || material.isAir() || !material.isItem()) {
            material = fallback.material();
        }
        boolean glow = sec.getBoolean("glow", fallback.glow());
        String name = sec.getString("name", fallback.name());
        List<String> lore = sec.contains("lore") ? List.copyOf(sec.getStringList("lore")) : fallback.lore();
        int customModelData = sec.getInt("custom-model-data", fallback.customModelData());
        return new IconSettings(material, glow, name, lore, customModelData);
    }

    // ------------------------------------------------------------------
    // Rendering
    // ------------------------------------------------------------------

    /** 플레이어에게 달력 GUI를 엽니다. (당일 이미 받았어도 /attendance 로 다시 열어 구경·확인 가능) */
    public void open(Player player) {
        open(player, null);
    }

    /**
     * 1.4.1: onBack이 null이 아니면 하단 왼쪽에 "← 돌아가기" 버튼(ARROW)을 그리고,
     * 클릭 시 onBack.run()을 실행합니다. (기존 1인자 open은 null을 넘겨 호환 유지)
     */
    public void open(Player player, Runnable onBack) {
        if (player == null) {
            return;
        }
        if (!player.hasPermission("roycore.attendance.use")) {
            plugin.configManager().send(player, "no-permission", Map.of());
            return;
        }
        CalendarSnapshot snapshot = attendanceService.getCalendar(player);
        player.openInventory(buildInventory(snapshot, onBack));
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6F, 1.2F);
    }

    /** 달력 정보로 54칸 GUI 인벤토리를 만듭니다. (온라인 플레이어 없이도 호출 가능 — 자동 검증용) */
    public Inventory buildInventory(CalendarSnapshot snapshot) {
        return buildInventory(snapshot, null);
    }

    /** 1.4.1: onBack 콜백을 담은 달력 GUI 인벤토리를 만듭니다. (onBack == null이면 뒤로가기 버튼 없음) */
    public Inventory buildInventory(CalendarSnapshot snapshot, Runnable onBack) {
        CalendarHolder holder = new CalendarHolder(snapshot.playerId(), onBack);
        Map<String, String> titlePlaceholders = basePlaceholders(snapshot);
        Inventory inventory = Bukkit.createInventory(holder, SIZE, Text.parse(title, titlePlaceholders));
        holder.setInventory(inventory);
        render(inventory, snapshot);
        return inventory;
    }

    /** 인벤토리 내용을 현재 달력 상태로 다시 그립니다. (수령 직후 즉시 갱신) */
    public void render(Inventory inventory, CalendarSnapshot snapshot) {
        if (inventory == null || snapshot == null) {
            return;
        }
        ItemStack filler = ItemUtil.create(fillerMaterial, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < Math.min(SIZE, inventory.getSize()); i++) {
            inventory.setItem(i, filler);
        }
        for (int d = 1; d <= DAYS_PER_CYCLE; d++) {
            CalendarDay day = snapshot.day(d);
            if (day == null) {
                continue;
            }
            IconSettings icon = switch (day.status()) {
                case CLAIMED -> claimedIcon;
                case MISSED -> missedIcon;
                case TODAY -> todayIcon;
                case UPCOMING -> upcomingIcon;
            };
            Map<String, String> placeholders = dayPlaceholders(snapshot, day);
            List<String> lore = new ArrayList<>(icon.lore());
            if (day.milestone() && milestoneLore != null && !milestoneLore.isBlank()) {
                lore.add(milestoneLore);
            }
            inventory.setItem(slotForDay(d), ItemUtil.create(
                    icon.material(),
                    1,
                    icon.name(),
                    lore,
                    icon.glow(),
                    icon.customModelData(),
                    false,
                    placeholders
            ));
        }

        Map<String, String> base = basePlaceholders(snapshot);
        if (infoSlot >= 0 && infoSlot < SIZE && dayForSlot(infoSlot) < 0) {
            inventory.setItem(infoSlot, buildIcon(infoIcon, base));
        }
        if (shopSlot >= 0 && shopSlot < SIZE && dayForSlot(shopSlot) < 0) {
            inventory.setItem(shopSlot, buildIcon(shopIcon, base));
        }
        if (seasonSlot >= 0 && seasonSlot < SIZE && dayForSlot(seasonSlot) < 0) {
            inventory.setItem(seasonSlot, buildIcon(seasonIcon, base));
        }
        // 1.4.1: /roy 허브에서 열었을 때만(onBack != null) 하단 왼쪽에 뒤로가기 버튼
        if (backSlot >= 0 && backSlot < SIZE && dayForSlot(backSlot) < 0
                && inventory.getHolder() instanceof CalendarHolder calendarHolder && calendarHolder.onBack() != null) {
            inventory.setItem(backSlot, buildIcon(BACK_ICON, base));
        }
    }

    private ItemStack buildIcon(IconSettings icon, Map<String, String> placeholders) {
        return ItemUtil.create(
                icon.material(),
                1,
                icon.name(),
                icon.lore(),
                icon.glow(),
                icon.customModelData(),
                false,
                placeholders
        );
    }

    private Map<String, String> basePlaceholders(CalendarSnapshot snapshot) {
        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("player", snapshot.playerName() == null ? "" : snapshot.playerName());
        placeholders.put("balance", String.valueOf(snapshot.balance()));
        placeholders.put("streak", String.valueOf(snapshot.streak()));
        placeholders.put("best", String.valueOf(snapshot.bestStreak()));
        placeholders.put("total", String.valueOf(snapshot.totalDays()));
        placeholders.put("cycle", String.valueOf(snapshot.cycleNumber()));
        placeholders.put("day", String.valueOf(snapshot.dayNum()));
        placeholders.put("cycleStart", snapshot.cycleStartDate().toString());
        placeholders.put("cycleEnd", snapshot.cycleEndDate().toString());
        placeholders.put("today", snapshot.today().toString());
        placeholders.put("claimed", String.valueOf(snapshot.claimedCount()));
        placeholders.put("missed", String.valueOf(snapshot.missedCount()));
        placeholders.put("progress", snapshot.claimedCount() + "/" + DAYS_PER_CYCLE);
        placeholders.put("dailyCoins", String.valueOf(attendanceService.getDailyCoins()));
        return placeholders;
    }

    private Map<String, String> dayPlaceholders(CalendarSnapshot snapshot, CalendarDay day) {
        Map<String, String> placeholders = basePlaceholders(snapshot);
        placeholders.put("day", String.valueOf(day.dayNum()));
        placeholders.put("date", day.date().toString());
        placeholders.put("milestoneBonus", milestoneText(day.dayNum()));
        return placeholders;
    }

    private String milestoneText(int dayNum) {
        MilestoneReward milestone = attendanceService.getMilestone(dayNum);
        if (milestone == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        if (milestone.bonusCoins() > 0L) {
            builder.append('+').append(milestone.bonusCoins()).append(" 코인");
        }
        if (!milestone.bonusItems().isEmpty()) {
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append("+ 아이템 ").append(milestone.bonusItems().size()).append("종");
        }
        return builder.toString();
    }

    // ------------------------------------------------------------------
    // Click handling
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof CalendarHolder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        handleClick(player, top, event.getRawSlot());
    }

    /** 달력 GUI 슬롯 클릭 처리 — 반환값은 무언가 동작했는지 여부. (자동 검증에서 직접 호출) */
    public boolean handleClick(Player player, Inventory top, int rawSlot) {
        if (player == null || top == null || !(top.getHolder() instanceof CalendarHolder holder)) {
            return false;
        }
        if (rawSlot < 0 || rawSlot >= top.getSize()) {
            return false;
        }
        // 1.4.1: 뒤로가기 버튼 — 클릭하면 onBack 실행(/roy 메인으로 복귀)
        if (rawSlot == backSlot && holder.onBack() != null) {
            holder.onBack().run();
            return true;
        }
        if (rawSlot == shopSlot) {
            plugin.getAttendanceShop().open(player);
            return true;
        }
        int dayNum = dayForSlot(rawSlot);
        if (dayNum < 0) {
            return false;
        }
        handleDayClick(player, dayNum, top);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof CalendarHolder) {
            event.setCancelled(true);
        }
    }

    private void handleDayClick(Player player, int dayNum, Inventory inventory) {
        CalendarSnapshot snapshot = attendanceService.getCalendar(player);
        CalendarDay day = snapshot.day(dayNum);
        if (dayNum != snapshot.dayNum()) {
            // 놓친 날(X) 클릭은 실패음만, 수령 완료/아직 안 온 날은 무반응(클릭 불가).
            if (day != null && day.status() == CalendarDayStatus.MISSED) {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7F, 0.8F);
            }
            return;
        }
        if (snapshot.todayClaimed()) {
            plugin.configManager().send(player, "attendance-already", Map.of());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7F, 0.8F);
            render(inventory, snapshot);
            return;
        }

        CalendarClaimResult result = attendanceService.claimToday(player);
        switch (result.status()) {
            case SUCCESS -> {
                CalendarSnapshot after = attendanceService.getCalendar(player);
                render(inventory, after);
                Map<String, String> placeholders = new LinkedHashMap<>();
                placeholders.put("day", String.valueOf(result.dayNum()));
                placeholders.put("coins", String.valueOf(result.dailyCoins()));
                placeholders.put("totalCoins", String.valueOf(result.totalCoins()));
                placeholders.put("streak", String.valueOf(result.streak()));
                placeholders.put("balance", String.valueOf(result.balance()));
                plugin.configManager().send(player, "attendance-claimed", placeholders);
                if (result.hasMilestone()) {
                    MilestoneReward milestone = result.milestone();
                    if (!milestone.message().isBlank()) {
                        Map<String, String> milestonePlaceholders = new LinkedHashMap<>(placeholders);
                        milestonePlaceholders.put("day", String.valueOf(milestone.day()));
                        milestonePlaceholders.put("coins", String.valueOf(milestone.bonusCoins()));
                        player.sendMessage(plugin.configManager().prefix()
                                .append(Text.parse(milestone.message(), milestonePlaceholders)));
                    }
                }
                if (result.autoConvertedGifts() > 0) {
                    plugin.configManager().send(player, "attendance-auto-converted", Map.of(
                            "gifts", String.valueOf(result.autoConvertedGifts()),
                            "threshold", String.valueOf(plugin.configManager().getLong("attendance.auto-convert.coins-per-gift", 100L))
                    ));
                }
                int claimedPending = attendanceService.claimPendingRewards(player);
                if (claimedPending > 0) {
                    plugin.configManager().send(player, "attendance-pending-claimed", Map.of(
                            "count", String.valueOf(claimedPending)
                    ));
                }
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0F, 1.3F);
                scheduleClaimTitle(player, result);
            }
            case ALREADY_CLAIMED -> {
                plugin.configManager().send(player, "attendance-already", Map.of());
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7F, 0.8F);
                render(inventory, attendanceService.getCalendar(player));
            }
            case ERROR -> plugin.configManager().send(player, "attendance-error", Map.of());
        }
    }

    /**
     * 수령 클릭 직후 {@code attendance.login-title.delay-ticks} 뒤에 화면 중앙 타이틀 + 효과음을 보여 줍니다.
     * (리소스팩 강제 로딩으로 화면이 새로고침된 뒤 클릭하므로, 타이틀이 지워지지 않고 보입니다)
     */
    private void scheduleClaimTitle(Player player, CalendarClaimResult result) {
        var cfg = plugin.configManager();
        if (!cfg.getBoolean("attendance.login-title.enabled", true)) {
            return;
        }
        int delayTicks = Math.max(0, Math.min(200, cfg.getInt("attendance.login-title.delay-ticks", 60)));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            Map<String, String> placeholders = new LinkedHashMap<>();
            placeholders.put("coins", String.valueOf(result.dailyCoins()));
            placeholders.put("totalCoins", String.valueOf(result.totalCoins()));
            placeholders.put("streak", String.valueOf(result.streak()));
            placeholders.put("balance", String.valueOf(result.balance()));
            placeholders.put("day", String.valueOf(result.dayNum()));
            placeholders.put("cycle", String.valueOf(result.cycleNumber()));
            if (result.hasMilestone()) {
                placeholders.put("milestoneDay", String.valueOf(result.milestone().day()));
                placeholders.put("bonusCoins", String.valueOf(result.milestone().bonusCoins()));
            }

            String titleRaw = cfg.getString("attendance.login-title.title", "<gold><bold>출석 완료!</bold></gold>");
            String subtitleRaw = cfg.getString("attendance.login-title.subtitle",
                    "<yellow>+{totalCoins} 코인 지급</yellow> <gray>· {day}일차 · 연속 {streak}일째</gray>");
            if (result.hasMilestone()) {
                String suffix = cfg.getString("attendance.login-title.milestone-suffix",
                        " <gold>· {day}일 연속 보너스 +{bonusCoins} 코인!</gold>");
                subtitleRaw = subtitleRaw + suffix;
            }
            int fadeIn = Math.max(0, cfg.getInt("attendance.login-title.fade-in-ms", 300));
            int stay = Math.max(0, cfg.getInt("attendance.login-title.stay-ms", 3000));
            int fadeOut = Math.max(0, cfg.getInt("attendance.login-title.fade-out-ms", 700));
            Title title = Title.title(
                    Text.parse(titleRaw, placeholders),
                    Text.parse(subtitleRaw, placeholders),
                    Title.Times.times(Duration.ofMillis(fadeIn), Duration.ofMillis(stay), Duration.ofMillis(fadeOut))
            );
            player.showTitle(title);

            String soundName = result.hasMilestone()
                    ? cfg.getString("attendance.login-title.milestone-sound", "ENTITY_PLAYER_LEVELUP")
                    : cfg.getString("attendance.login-title.sound", "ENTITY_EXPERIENCE_ORB_PICKUP");
            Sound fallback = result.hasMilestone() ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_EXPERIENCE_ORB_PICKUP;
            Sound sound = SoundResolver.resolve(plugin.getLogger(), soundName, fallback);
            float volume = (float) cfg.getDouble("attendance.login-title.volume", 1.0D);
            float pitch = (float) cfg.getDouble("attendance.login-title.pitch", 1.0D);
            player.playSound(player.getLocation(), sound, volume, pitch);
        }, delayTicks);
    }

    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof CalendarHolder) {
                player.closeInventory();
            }
        }
    }

    private static final class CalendarHolder implements InventoryHolder {
        private final UUID playerId;
        private final Runnable onBack;
        private Inventory inventory;

        private CalendarHolder(UUID playerId, Runnable onBack) {
            this.playerId = playerId;
            this.onBack = onBack;
        }

        private Runnable onBack() {
            return onBack;
        }

        @SuppressWarnings("unused")
        private UUID playerId() {
            return playerId;
        }

        private void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return Objects.requireNonNull(inventory, "inventory");
        }
    }
}
