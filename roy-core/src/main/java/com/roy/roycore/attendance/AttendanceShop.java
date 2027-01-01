package com.roy.roycore.attendance;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.portal.PortalItemFactory;
import com.roy.roycore.portal.ReturnScrollMapManager;
import com.roy.roycore.util.ItemUtil;
import com.roy.roycore.util.Text;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiPredicate;
import java.util.logging.Level;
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
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapView;

/** GUI attendance shop. Items and actions are fully config-driven and extensible by other plugins. */
public final class AttendanceShop implements Listener {
    /** 1.7.5: 마을 상점 '일일 무료 귀환주문서' — 하루 N회 0코인 무료 구매 (기본 2회 · shop.free-return-scroll.* · 05:00 KST 초기화). */
    public static final String FREE_RETURN_SCROLL_ACTION = "free_return_scroll";
    /** 1.7.6: '귀환주문서 (일일 무료)' 슬롯 — 9×5 상점 4줄(27~35)의 29번 (2줄 11번 귀환주문서 바로 아래). */
    public static final int FREE_RETURN_SCROLL_SLOT = 29;
    /** 1.7.6: 마을 상점 '오늘의 식량 (일일 무료)' — 하루 N회 0코인 · 무작위 음식 1종 × amount개 (shop.free-random-food.* · 05:00 KST 초기화). */
    public static final String FREE_RANDOM_FOOD_ACTION = "free_random_food";
    /** 1.7.6: '오늘의 식량 (일일 무료)' 슬롯 — 9×5 상점 4줄(27~35)의 33번 (2줄 15번 황금사과 바로 아래). */
    public static final int FREE_RANDOM_FOOD_SLOT = 33;
    /** 1.7.6: 무료 음식 풀 기본값 7종 — shop.free-random-food.pool 이 없거나 비어 있을 때 사용. */
    public static final List<Material> DEFAULT_FREE_RANDOM_FOOD_POOL = List.of(
            Material.COOKED_BEEF,
            Material.COOKED_PORKCHOP,
            Material.COOKED_RABBIT,
            Material.COOKED_CHICKEN,
            Material.COOKED_SALMON,
            Material.COOKED_COD,
            Material.COOKED_MUTTON);
    /** 1.7.6: 무료 음식 7종의 한글 이름 (채팅 안내·로어 {foods} 표시용). */
    private static final Map<Material, String> FREE_FOOD_NAMES = Map.of(
            Material.COOKED_BEEF, "익힌 소고기",
            Material.COOKED_PORKCHOP, "익힌 돼지고기",
            Material.COOKED_RABBIT, "익힌 토끼고기",
            Material.COOKED_CHICKEN, "익힌 닭고기",
            Material.COOKED_SALMON, "익힌 연어",
            Material.COOKED_COD, "익힌 대구",
            Material.COOKED_MUTTON, "익힌 양고기");

    private final RoyCorePlugin plugin;
    private final AttendanceService attendanceService;
    private final PortalItemFactory portalItemFactory;
    private final DailyFreeClaimService freeClaims;
    private final Map<String, ShopPurchaseHandler> handlers = new LinkedHashMap<>();
    private final Map<String, BiPredicate<Player, ShopItem>> guards = new LinkedHashMap<>();
    private final Map<Integer, ShopItem> itemsBySlot = new LinkedHashMap<>();
    private final Map<String, ShopItem> itemsById = new LinkedHashMap<>();

    private String title = "<dark_aqua><bold>출석 상점</bold></dark_aqua>";
    private int rows = 3;
    private Material fillerMaterial = Material.GRAY_STAINED_GLASS_PANE;
    private List<ShopItem> items = List.of();
    private boolean freeReturnScrollEnabled = true;
    private int freeReturnScrollDailyLimit = 2;
    private boolean freeRandomFoodEnabled = true;
    private int freeRandomFoodDailyLimit = 1;
    private int freeRandomFoodAmount = 10;
    private List<Material> freeRandomFoodPool = List.copyOf(DEFAULT_FREE_RANDOM_FOOD_POOL);
    /** 1.7.6: 직전에 지급한 무료 음식 이름 (채팅 안내 {item} 치환용 · 지급 직후 1회만 사용). */
    private final Map<UUID, String> lastFreeFoodName = new ConcurrentHashMap<>();

    public AttendanceShop(
            RoyCorePlugin plugin,
            AttendanceService attendanceService,
            PortalItemFactory portalItemFactory,
            DailyFreeClaimService freeClaims
    ) {
        this.plugin = plugin;
        this.attendanceService = attendanceService;
        this.portalItemFactory = portalItemFactory;
        this.freeClaims = freeClaims;
        registerBuiltInHandlers();
    }

    /** 1.7.5: '귀환주문서 (일일 무료)' 기능 ON/OFF (shop.free-return-scroll.enabled). */
    public boolean freeReturnScrollEnabled() {
        return freeReturnScrollEnabled && freeReturnScrollDailyLimit > 0;
    }

    /** 1.7.5: '귀환주문서 (일일 무료)' 하루 한도 (shop.free-return-scroll.daily-limit · 기본 2). */
    public int freeReturnScrollDailyLimit() {
        return freeReturnScrollDailyLimit;
    }

    /** 1.7.5: 이 플레이어의 오늘 남은 무료 귀환주문서 횟수 (05:00 KST 기준 · 없으면 0). */
    public int freeReturnScrollRemaining(Player player) {
        if (player == null || freeClaims == null) {
            return 0;
        }
        return freeClaims.remaining(player.getUniqueId(), DailyFreeClaimService.ITEM_FREE_RETURN_SCROLL,
                DailyFreeClaimService.currentDayKey(), freeReturnScrollDailyLimit);
    }

    /** 1.7.6: '오늘의 식량 (일일 무료)' 기능 ON/OFF (shop.free-random-food.enabled · 한도 > 0 · 음식 풀 1종 이상). */
    public boolean freeRandomFoodEnabled() {
        return freeRandomFoodEnabled && freeRandomFoodDailyLimit > 0 && !freeRandomFoodPool.isEmpty();
    }

    /** 1.7.6: '오늘의 식량 (일일 무료)' 하루 한도 (shop.free-random-food.daily-limit · 기본 1 · 0~10). */
    public int freeRandomFoodDailyLimit() {
        return freeRandomFoodDailyLimit;
    }

    /** 1.7.6: 한 번 받을 때 지급하는 음식 개수 (shop.free-random-food.amount · 기본 10 · 1~64). */
    public int freeRandomFoodAmount() {
        return Math.max(1, Math.min(64, freeRandomFoodAmount));
    }

    /** 1.7.6: 무작위 지급 음식 풀 (shop.free-random-food.pool · Material 목록). */
    public List<Material> freeRandomFoodPool() {
        return freeRandomFoodPool;
    }

    /** 1.7.6: 이 플레이어의 오늘 남은 무료 음식 횟수 (05:00 KST 기준 · 없으면 0). */
    public int freeRandomFoodRemaining(Player player) {
        if (player == null || freeClaims == null) {
            return 0;
        }
        return freeClaims.remaining(player.getUniqueId(), DailyFreeClaimService.ITEM_FREE_RANDOM_FOOD,
                DailyFreeClaimService.currentDayKey(), freeRandomFoodDailyLimit);
    }

    /** 1.7.6: 무료 음식 재질의 한글 이름 (모르는 재질은 소문자 이름으로 대체). */
    public static String foodName(Material material) {
        if (material == null) {
            return "";
        }
        return FREE_FOOD_NAMES.getOrDefault(material, material.name().toLowerCase(Locale.ROOT).replace('_', ' '));
    }

    private void registerBuiltInHandlers() {
        registerHandler("portal_scroll", (player, item) -> {
            List<ItemStack> scrolls = portalItemFactory.createScrolls(Math.max(1, item.rewardAmount()));
            return attendanceService.grantItemsSafely(player, scrolls, "shop:" + item.id());
        });
        // 1.0.0 상점 설정과의 호환 별칭 (예전 portal_item = 지금의 귀환 주문서)
        registerHandler("portal_item", (player, item) -> {
            List<ItemStack> scrolls = portalItemFactory.createScrolls(Math.max(1, item.rewardAmount()));
            return attendanceService.grantItemsSafely(player, scrolls, "shop:" + item.id());
        });
        registerHandler("town_portal", (player, item) -> {
            ItemStack portal = portalItemFactory.createTownPortal();
            return attendanceService.grantItemSafely(player, portal, "shop:" + item.id());
        });
        // 1인 1마을 포탈: 이미 소지(인벤토리·오프핸드·커서)하거나 대기 보관함에 있으면 구매 차단
        registerGuard("town_portal", (player, item) -> {
            boolean owned = portalItemFactory.hasTownPortal(player)
                    || attendanceService.countPendingItems(player.getUniqueId(), portalItemFactory::isTownPortal) > 0;
            if (owned) {
                plugin.configManager().send(player, "townportal-limit", Map.of());
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
                return false;
            }
            return true;
        });
        registerHandler("vanilla_item", (player, item) -> {
            Map<String, String> placeholders = placeholders(player, item);
            ItemStack reward = ItemUtil.create(
                    item.material(),
                    Math.max(1, item.rewardAmount()),
                    item.displayName(),
                    item.rewardLore(),
                    item.glow(),
                    item.customModelData(),
                    false,
                    placeholders
            );
            return attendanceService.grantItemSafely(player, reward, "shop:" + item.id());
        });
        registerHandler("command", (player, item) -> {
            if (item.command() == null || item.command().isBlank()) {
                return false;
            }
            String command = item.command().replace("{player}", player.getName());
            return Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        });
        // 1.7.5: 귀환주문서 (일일 무료) — 0 코인 · 하루 N회(기본 2회, 05:00 KST 초기화) · DB roycore_daily_free_claims 영구 기록.
        //   guard: 오늘 남은 횟수 검사(0이면 안내 후 차단) / handler: 횟수 원자적 차감 → 기존 귀환 주문서 안전 지급 → 실패 시 차감 되돌리기.
        registerGuard(FREE_RETURN_SCROLL_ACTION, (player, item) -> {
            int limit = Math.max(0, freeReturnScrollDailyLimit);
            if (!freeReturnScrollEnabled || limit <= 0) {
                plugin.configManager().send(player, "attendance-shop-unavailable", Map.of());
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
                return false;
            }
            int used = freeClaims == null ? limit : freeClaims.used(player.getUniqueId(),
                    DailyFreeClaimService.ITEM_FREE_RETURN_SCROLL, DailyFreeClaimService.currentDayKey());
            if (used >= limit) {
                plugin.configManager().send(player, "attendance-shop-free-limit", Map.of("limit", String.valueOf(limit)));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
                return false;
            }
            return true;
        });
        registerHandler(FREE_RETURN_SCROLL_ACTION, (player, item) -> {
            int limit = Math.max(0, freeReturnScrollDailyLimit);
            if (!freeReturnScrollEnabled || limit <= 0 || freeClaims == null) {
                return false;
            }
            String dayKey = DailyFreeClaimService.currentDayKey();
            DailyFreeClaimService.ClaimResult claim = freeClaims.tryClaim(
                    player.getUniqueId(), DailyFreeClaimService.ITEM_FREE_RETURN_SCROLL, dayKey, limit);
            if (!claim.success()) {
                return false; // 동시 클릭 등으로 먼저 소진된 경우 — 코인 차감 없음 · 지급 없음
            }
            List<ItemStack> scrolls = portalItemFactory.createScrolls(Math.max(1, item.rewardAmount()));
            boolean granted = attendanceService.grantItemsSafely(player, scrolls, "shop:" + item.id());
            if (!granted) {
                // 지급 실패(대기 보관함 저장 오류) — 소모한 횟수 1회를 되돌려 분실·중복 차감 없음
                freeClaims.rollback(player.getUniqueId(), DailyFreeClaimService.ITEM_FREE_RETURN_SCROLL, dayKey);
                return false;
            }
            return true;
        });
        // 1.7.6: 오늘의 식량 (일일 무료) — 0 코인 · 하루 N회(기본 1회, 05:00 KST 초기화) · 무작위 음식 1종 × amount개.
        //   DailyFreeClaimService(item_key = free_random_food) 재사용: 원자적 차감 → 지급 → 실패 시 차감 되돌리기.
        registerGuard(FREE_RANDOM_FOOD_ACTION, (player, item) -> {
            int limit = Math.max(0, freeRandomFoodDailyLimit);
            if (!freeRandomFoodEnabled || limit <= 0 || freeRandomFoodPool.isEmpty()) {
                plugin.configManager().send(player, "attendance-shop-unavailable", Map.of());
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
                return false;
            }
            int used = freeClaims == null ? limit : freeClaims.used(player.getUniqueId(),
                    DailyFreeClaimService.ITEM_FREE_RANDOM_FOOD, DailyFreeClaimService.currentDayKey());
            if (used >= limit) {
                plugin.configManager().send(player, "attendance-shop-free-limit", Map.of("limit", String.valueOf(limit)));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
                return false;
            }
            return true;
        });
        registerHandler(FREE_RANDOM_FOOD_ACTION, (player, item) -> {
            int limit = Math.max(0, freeRandomFoodDailyLimit);
            if (!freeRandomFoodEnabled || limit <= 0 || freeRandomFoodPool.isEmpty() || freeClaims == null) {
                return false;
            }
            String dayKey = DailyFreeClaimService.currentDayKey();
            DailyFreeClaimService.ClaimResult claim = freeClaims.tryClaim(
                    player.getUniqueId(), DailyFreeClaimService.ITEM_FREE_RANDOM_FOOD, dayKey, limit);
            if (!claim.success()) {
                return false; // 동시 클릭 등으로 먼저 소진된 경우 — 지급 없음
            }
            Material picked = freeRandomFoodPool.get(ThreadLocalRandom.current().nextInt(freeRandomFoodPool.size()));
            ItemStack food = new ItemStack(picked, freeRandomFoodAmount());
            boolean granted = attendanceService.grantItemSafely(player, food, "shop:" + item.id());
            if (!granted) {
                // 지급 실패(대기 보관함 저장 오류) — 소모한 횟수 1회를 되돌려 분실·중복 차감 없음
                freeClaims.rollback(player.getUniqueId(), DailyFreeClaimService.ITEM_FREE_RANDOM_FOOD, dayKey);
                return false;
            }
            lastFreeFoodName.put(player.getUniqueId(), foodName(picked));
            return true;
        });
    }

    /**
     * Registers or replaces a custom shop action handler. Pass null to remove an action.
     * Example action key: {@code royrpg:skill_book}.
     */
    public void registerHandler(String action, ShopPurchaseHandler handler) {
        if (action == null || action.isBlank()) {
            return;
        }
        String key = action.trim().toLowerCase(Locale.ROOT);
        if (handler == null) {
            handlers.remove(key);
        } else {
            handlers.put(key, handler);
        }
    }

    /**
     * Registers a purchase guard that runs BEFORE coins are deducted. Return false to block
     * the purchase (the guard is responsible for any feedback message).
     */
    public void registerGuard(String action, BiPredicate<Player, ShopItem> guard) {
        if (action == null || action.isBlank()) {
            return;
        }
        String key = action.trim().toLowerCase(Locale.ROOT);
        if (guard == null) {
            guards.remove(key);
        } else {
            guards.put(key, guard);
        }
    }

    public void reload() {
        var cfg = plugin.configManager();
        var raw = cfg.raw();
        title = raw.getString("attendance.shop.title", "<dark_aqua><bold>출석 상점</bold></dark_aqua>");
        // 1.7.6: 기본 9×5 = 45칸 (2줄 유료 7종 10~16 · 4줄 일일 무료 29·33 · 5줄 36번 뒤로가기)
        rows = Math.max(1, Math.min(6, raw.getInt("attendance.shop.rows", 5)));
        Material filler = cfg.getMaterial("attendance.shop.filler-material", Material.GRAY_STAINED_GLASS_PANE);
        fillerMaterial = filler.isItem() && !filler.isAir() ? filler : Material.GRAY_STAINED_GLASS_PANE;
        // 1.7.5: '귀환주문서 (일일 무료)' — shop.free-return-scroll.enabled / daily-limit (기본 true / 2)
        freeReturnScrollEnabled = raw.getBoolean("shop.free-return-scroll.enabled", true);
        freeReturnScrollDailyLimit = Math.max(0, Math.min(10, raw.getInt("shop.free-return-scroll.daily-limit", 2)));
        // 1.7.6: '오늘의 식량 (일일 무료)' — shop.free-random-food.enabled / daily-limit(0~10) / amount(1~64) / pool(기본 7종)
        freeRandomFoodEnabled = raw.getBoolean("shop.free-random-food.enabled", true);
        freeRandomFoodDailyLimit = Math.max(0, Math.min(10, raw.getInt("shop.free-random-food.daily-limit", 1)));
        freeRandomFoodAmount = Math.max(1, Math.min(64, raw.getInt("shop.free-random-food.amount", 10)));
        freeRandomFoodPool = parseFreeFoodPool(raw.getStringList("shop.free-random-food.pool"));

        Map<Integer, ShopItem> bySlot = new LinkedHashMap<>();
        Map<String, ShopItem> byId = new LinkedHashMap<>();
        ConfigurationSection itemsSection = raw.getConfigurationSection("attendance.shop.items");
        if (itemsSection != null) {
            for (String id : itemsSection.getKeys(false)) {
                ConfigurationSection sec = itemsSection.getConfigurationSection(id);
                if (sec == null || !sec.getBoolean("enabled", true)) {
                    continue;
                }
                String rawAction = sec.getString("action", "vanilla_item").trim().toLowerCase(Locale.ROOT);
                // 1.7.5: 무료 귀환주문서 기능이 꺼져 있으면(enabled: false 또는 daily-limit: 0) 상점에서 숨깁니다.
                if (FREE_RETURN_SCROLL_ACTION.equals(rawAction) && (!freeReturnScrollEnabled || freeReturnScrollDailyLimit <= 0)) {
                    continue;
                }
                // 1.7.6: 무료 음식 기능이 꺼져 있으면(enabled: false · daily-limit: 0 · 음식 풀 없음) 상점에서 숨깁니다.
                if (FREE_RANDOM_FOOD_ACTION.equals(rawAction) && !freeRandomFoodEnabled()) {
                    continue;
                }
                int slot = sec.getInt("slot", -1);
                if (slot < 0 || slot >= 54) {
                    plugin.getLogger().warning("출석 상점 상품 '" + id + "'의 slot(" + slot + ")이 0~53 범위를 벗어나 건너뜁니다.");
                    continue;
                }
                if (slot >= rows * 9) {
                    int neededRows = Math.min(6, (slot / 9) + 1);
                    if (neededRows > rows && neededRows <= 6) {
                        rows = neededRows;
                    } else if (slot >= rows * 9) {
                        plugin.getLogger().warning("출석 상점 상품 '" + id + "'의 slot(" + slot + ")이 상점 크기(" + (rows * 9) + ")를 넘어 건너뜁니다.");
                        continue;
                    }
                }
                if (bySlot.containsKey(slot)) {
                    plugin.getLogger().warning("출석 상점 slot " + slot + "이 중복되어 상품 '" + id + "'을 건너뜁니다.");
                    continue;
                }
                long cost = Math.max(0L, sec.getLong("cost", 0L));
                String action = rawAction;
                Material material = Material.matchMaterial(sec.getString("material", "STONE"));
                if (material == null || material.isAir() || !material.isItem()) {
                    plugin.getLogger().warning("출석 상점 상품 '" + id + "'의 material이 올바르지 않아 STONE을 대신 사용합니다.");
                    material = Material.STONE;
                }
                int amount = Math.max(1, Math.min(64, sec.getInt("amount", 1)));
                String displayName = sec.getString("display-name", "<white>" + id + "</white>");
                List<String> guiLore = List.copyOf(sec.getStringList("lore"));
                List<String> rewardLore = sec.contains("reward-lore")
                        ? List.copyOf(sec.getStringList("reward-lore"))
                        : guiLore;
                boolean glow = sec.getBoolean("glow", false);
                int customModelData = sec.getInt("custom-model-data", -1);
                String command = sec.getString("command", "");
                ShopItem item = new ShopItem(
                        id,
                        slot,
                        cost,
                        action,
                        material,
                        amount,
                        displayName,
                        guiLore,
                        rewardLore,
                        glow,
                        customModelData,
                        command
                );
                bySlot.put(slot, item);
                byId.put(id, item);
            }
        }
        itemsBySlot.clear();
        itemsBySlot.putAll(bySlot);
        itemsById.clear();
        itemsById.putAll(byId);
        items = List.copyOf(bySlot.values());
        plugin.getLogger().info("출석 상점 상품 " + items.size() + "개를 불러왔습니다.");
    }

    public List<ShopItem> getItems() {
        return items;
    }

    public ShopItem getItem(String id) {
        return itemsById.get(id);
    }

    public void open(Player player) {
        open(player, null, true);
    }

    /**
     * 1.4.1: onBack이 null이 아니면 하단 왼쪽에 "← 돌아가기" 버튼(ARROW)을 그리고,
     * 클릭 시 onBack.run()을 실행합니다. (기존 1인자 open은 null을 넘겨 호환 유지)
     */
    public void open(Player player, Runnable onBack) {
        open(player, onBack, true);
    }

    private void open(Player player, Runnable onBack, boolean announce) {
        if (player == null) {
            return;
        }
        if (items.isEmpty()) {
            plugin.configManager().send(player, "attendance-shop-empty", Map.of());
            return;
        }
        int size = Math.max(9, rows * 9);
        int backSlot = onBack == null ? -1 : resolveBackSlot(size);
        ShopHolder holder = new ShopHolder(onBack, backSlot);
        Inventory inventory = Bukkit.createInventory(holder, size, Text.parse(title));
        holder.setInventory(inventory);
        ItemStack filler = ItemUtil.create(fillerMaterial, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < size; i++) {
            inventory.setItem(i, filler);
        }
        for (ShopItem item : items) {
            if (item.slot() < size) {
                inventory.setItem(item.slot(), buildDisplayItem(item, player));
            }
        }
        // 1.4.1: /roy 허브에서 열었을 때만(onBack != null) 하단 왼쪽에 뒤로가기 버튼
        if (backSlot >= 0) {
            inventory.setItem(backSlot, backButton());
        }
        player.openInventory(inventory);
        if (announce) {
            plugin.configManager().send(player, "attendance-shop-opened", Map.of());
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8F, 1.1F);
        }
    }

    /** 1.4.1: 뒤로가기 버튼 슬롯 — 하단 줄 왼쪽부터 상품이 없는 첫 칸(없으면 -1). */
    private int resolveBackSlot(int size) {
        int start = (size / 9 - 1) * 9;
        for (int s = start; s < size; s++) {
            if (!itemsBySlot.containsKey(s)) {
                return s;
            }
        }
        return -1;
    }

    private static ItemStack backButton() {
        return ItemUtil.create(Material.ARROW, 1,
                "<yellow><bold>← 돌아가기</bold></yellow>",
                List.of("<gray>클릭하면 이전 메뉴(/roy)로 돌아갑니다</gray>"),
                false, -1, false, Map.of());
    }

    private ItemStack buildDisplayItem(ShopItem item, Player player) {
        Map<String, String> placeholders = placeholders(player, item);
        List<String> lore = new ArrayList<>(item.guiLore());
        // 1.5.1: OP는 코인 차감 없이 무료로 구매할 수 있다는 안내를 로어 끝에 붙입니다. (일반 유저에게는 보이지 않음)
        if (player.isOp()) {
            lore.add("<gold>OP 테스트: 무료 (코인 차감 없음)</gold>");
        }
        ItemStack display = ItemUtil.create(
                item.material(),
                Math.max(1, item.rewardAmount()),
                item.displayName(),
                lore,
                item.glow(),
                item.customModelData(),
                false,
                placeholders
        );
        // 1.2.2: 귀환 주문서 상품 아이콘을 상점에서도 실제로 그려진 128×128 그림(맵)으로 보여 줍니다.
        // (config의 attendance.shop.items.scroll.material: FILLED_MAP + portal.scroll.custom-map: true일 때)
        if (isScrollAction(item.action()) && display.getType() == Material.FILLED_MAP && portalItemFactory.scrollCustomMap()) {
            ItemMeta meta = display.getItemMeta();
            if (meta instanceof MapMeta mapMeta) {
                ReturnScrollMapManager maps = plugin.getReturnScrollMapManager();
                MapView view = maps == null ? null : maps.mapView();
                if (view != null) {
                    mapMeta.setMapView(view);
                    display.setItemMeta(meta);
                }
            }
        }
        return display;
    }

    private static boolean isScrollAction(String action) {
        if (action == null) {
            return false;
        }
        String key = action.trim().toLowerCase(Locale.ROOT);
        return key.equals("portal_scroll") || key.equals("portal_item") || key.equals(FREE_RETURN_SCROLL_ACTION);
    }

    private Map<String, String> placeholders(Player player, ShopItem item) {
        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("cost", String.valueOf(item.cost()));
        placeholders.put("amount", String.valueOf(item.rewardAmount()));
        placeholders.put("balance", String.valueOf(attendanceService.getBalance(player.getUniqueId())));
        placeholders.put("player", player.getName());
        // 1.7.5/1.7.6: 일일 무료 품목 전용 자리표시자 — 오늘 남은 횟수/한도 (05:00 KST 초기화)
        if (FREE_RETURN_SCROLL_ACTION.equalsIgnoreCase(item.action())) {
            int limit = Math.max(0, freeReturnScrollDailyLimit);
            int used = freeClaims == null ? 0 : freeClaims.used(player.getUniqueId(),
                    DailyFreeClaimService.ITEM_FREE_RETURN_SCROLL, DailyFreeClaimService.currentDayKey());
            putFreeStatus(placeholders, used, limit);
        } else if (FREE_RANDOM_FOOD_ACTION.equalsIgnoreCase(item.action())) {
            int limit = Math.max(0, freeRandomFoodDailyLimit);
            int used = freeClaims == null ? 0 : freeClaims.used(player.getUniqueId(),
                    DailyFreeClaimService.ITEM_FREE_RANDOM_FOOD, DailyFreeClaimService.currentDayKey());
            putFreeStatus(placeholders, used, limit);
            // 오늘의 식량: {amount}는 지급 개수(shop.free-random-food.amount), {foods}/{food-count}는 음식 풀 안내
            placeholders.put("amount", String.valueOf(freeRandomFoodAmount()));
            placeholders.put("foods", foodListText(freeRandomFoodPool));
            placeholders.put("food-count", String.valueOf(freeRandomFoodPool.size()));
        }
        return placeholders;
    }

    /** 1.7.5/1.7.6: 일일 무료 품목 로어·메시지용 {used} {remaining} {limit} {free-status} 자리표시자를 채웁니다. */
    private static void putFreeStatus(Map<String, String> placeholders, int used, int limit) {
        int remaining = Math.max(0, limit - used);
        placeholders.put("used", String.valueOf(used));
        placeholders.put("remaining", String.valueOf(remaining));
        placeholders.put("limit", String.valueOf(limit));
        placeholders.put("free-status", remaining > 0
                ? "<green>오늘 남은 횟수: " + remaining + "/" + limit + "</green>"
                : "<red>오늘 무료 수령 완료 (0/" + limit + ")</red>");
    }

    /** 1.7.6: 음식 풀을 '익힌 소고기, 익힌 돼지고기, ...' 처럼 한 줄로 이어 붙인 안내 문구. */
    private static String foodListText(List<Material> pool) {
        StringBuilder sb = new StringBuilder();
        for (Material m : pool) {
            if (!sb.isEmpty()) {
                sb.append(", ");
            }
            sb.append(foodName(m));
        }
        return sb.toString();
    }

    /** 1.7.6: shop.free-random-food.pool 목록을 Material로 변환 — 잘못된 이름은 건너뛰고, 비면 기본 7종. */
    private List<Material> parseFreeFoodPool(List<String> rawNames) {
        if (rawNames == null || rawNames.isEmpty()) {
            return List.copyOf(DEFAULT_FREE_RANDOM_FOOD_POOL);
        }
        List<Material> pool = new ArrayList<>();
        for (String name : rawNames) {
            if (name == null || name.isBlank()) {
                continue;
            }
            Material material = Material.matchMaterial(name.trim());
            if (material == null || material.isAir() || !material.isItem()) {
                plugin.getLogger().warning("shop.free-random-food.pool의 '" + name + "'은(는) 아이템 재질이 아니라 건너뜁니다.");
                continue;
            }
            if (!pool.contains(material)) {
                pool.add(material);
            }
        }
        if (pool.isEmpty()) {
            plugin.getLogger().warning("shop.free-random-food.pool에 유효한 음식이 없어 기본 7종을 사용합니다.");
            return List.copyOf(DEFAULT_FREE_RANDOM_FOOD_POOL);
        }
        return List.copyOf(pool);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof ShopHolder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        handleClick(player, top, event.getRawSlot());
    }

    /** 상점 GUI 슬롯 클릭 처리 — 반환값은 무언가 동작했는지 여부. (자동 검증에서 직접 호출) */
    public boolean handleClick(Player player, Inventory top, int rawSlot) {
        if (player == null || top == null || !(top.getHolder() instanceof ShopHolder holder)) {
            return false;
        }
        if (rawSlot < 0 || rawSlot >= top.getSize()) {
            return false;
        }
        // 1.4.1: 뒤로가기 버튼 — 클릭하면 onBack 실행(/roy 메인으로 복귀)
        if (rawSlot == holder.backSlot() && holder.onBack() != null) {
            holder.onBack().run();
            return true;
        }
        ShopItem item = itemsBySlot.get(rawSlot);
        if (item == null) {
            return false;
        }
        buy(player, item, holder.onBack());
        return true;
    }

    /** 1.4.1: 연 상점의 뒤로가기 버튼 슬롯 (없으면 -1). 자동 검증·문서용. */
    public int backSlotOf(Inventory top) {
        if (top != null && top.getHolder() instanceof ShopHolder holder) {
            return holder.backSlot();
        }
        return -1;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ShopHolder) {
            event.setCancelled(true);
        }
    }

    private void buy(Player player, ShopItem item, Runnable onBack) {
        // 1.5.1: OP 테스트 편의 — OP(player.isOp())는 모든 품목을 코인 차감 없이 무료로 구매합니다.
        // 일반 유저는 기존 코인 차감·잔액 부족 차단·구매 한도(가드)가 그대로 적용됩니다.
        boolean opFree = player.isOp();
        long balance = attendanceService.getBalance(player.getUniqueId());
        if (!opFree && balance < item.cost()) {
            plugin.configManager().send(player, "attendance-shop-no-coins", Map.of(
                    "cost", String.valueOf(item.cost()),
                    "balance", String.valueOf(balance)
            ));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            return;
        }
        String actionKey = item.action().toLowerCase(Locale.ROOT);
        ShopPurchaseHandler handler = handlers.get(actionKey);
        if (handler == null) {
            plugin.getLogger().warning("출석 상점 상품 '" + item.id() + "'의 action '" + item.action() + "'에 등록된 처리기가 없습니다. "
                    + "RoyRPG/RoyVisual 연동 시 shop.registerHandler(...)로 등록하세요.");
            plugin.configManager().send(player, "attendance-shop-unavailable", Map.of());
            return;
        }
        BiPredicate<Player, ShopItem> guard = guards.get(actionKey);
        if (guard != null && !guard.test(player, item)) {
            return;
        }
        if (!opFree && !attendanceService.trySpendCoins(player.getUniqueId(), item.cost())) {
            long updatedBalance = attendanceService.getBalance(player.getUniqueId());
            plugin.configManager().send(player, "attendance-shop-no-coins", Map.of(
                    "cost", String.valueOf(item.cost()),
                    "balance", String.valueOf(updatedBalance)
            ));
            return;
        }
        boolean delivered;
        try {
            delivered = handler.deliver(player, item);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "출석 상점 상품 '" + item.id() + "' 지급 중 오류", ex);
            delivered = false;
        }
        if (!delivered) {
            // OP 무료 구매는 차감한 코인이 없으니 환불하지 않습니다.
            if (!opFree && item.cost() > 0L) {
                attendanceService.addCoins(player.getUniqueId(), player.getName(), item.cost(), "shop-refund");
            }
            plugin.configManager().send(player, opFree ? "attendance-shop-failed-op" : "attendance-shop-failed", Map.of());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            return;
        }
        Map<String, String> placeholders = placeholders(player, item);
        String itemName = Text.plain(Text.parse(item.displayName(), placeholders));
        if (FREE_RETURN_SCROLL_ACTION.equalsIgnoreCase(item.action())) {
            // 1.7.5: 무료 일일 품목은 코인 차감 없음 — 남은 횟수를 함께 안내합니다.
            plugin.configManager().send(player, "attendance-shop-free-bought", Map.of(
                    "item", itemName,
                    "remaining", placeholders.getOrDefault("remaining", "0"),
                    "limit", placeholders.getOrDefault("limit", "0")
            ));
        } else if (FREE_RANDOM_FOOD_ACTION.equalsIgnoreCase(item.action())) {
            // 1.7.6: 오늘의 식량 (일일 무료) — 실제로 받은 음식 이름과 개수를 함께 안내합니다.
            String grantedFood = lastFreeFoodName.remove(player.getUniqueId());
            plugin.configManager().send(player, "attendance-shop-free-food-bought", Map.of(
                    "item", grantedFood == null ? itemName : grantedFood,
                    "amount", placeholders.getOrDefault("amount", String.valueOf(freeRandomFoodAmount())),
                    "remaining", placeholders.getOrDefault("remaining", "0"),
                    "limit", placeholders.getOrDefault("limit", "0")
            ));
        } else {
            plugin.configManager().send(player, opFree ? "attendance-shop-bought-op" : "attendance-shop-bought", Map.of(
                    "item", itemName,
                    "cost", String.valueOf(item.cost())
            ));
        }
        if (attendanceService.getPendingCount(player.getUniqueId()) > 0) {
            plugin.configManager().send(player, "attendance-shop-queued", Map.of());
        }
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0F, 1.2F);
        // 잔액 표시 갱신을 위해 상점을 조용히 다시 엽니다. (1.4.1: 뒤로가기 콜백 유지)
        open(player, onBack, false);
    }

    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof ShopHolder) {
                player.closeInventory();
            }
        }
    }

    private static final class ShopHolder implements InventoryHolder {
        private final Runnable onBack;
        private final int backSlot;
        private Inventory inventory;

        private ShopHolder(Runnable onBack, int backSlot) {
            this.onBack = onBack;
            this.backSlot = backSlot;
        }

        private Runnable onBack() {
            return onBack;
        }

        private int backSlot() {
            return backSlot;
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
