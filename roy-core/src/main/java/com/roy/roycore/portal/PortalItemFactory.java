package com.roy.roycore.portal;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.ItemUtil;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapView;
import org.bukkit.persistence.PersistentDataType;

/**
 * Builds the two PDC-signed RoyCore portal items (1-time return scroll and the reusable
 * personal town portal) and manages their ShapedRecipes.
 */
public final class PortalItemFactory {
    private static final String TAG_VERSION = "v1";

    private static final List<String> DEFAULT_SCROLL_LORE = List.of(
            "<gray>우클릭으로 집중하면 마을로 귀환합니다.</gray>",
            "<gray>출발한 위치는 월드별로 기억됩니다.</gray>",
            "<dark_gray>사용하면 1장이 소모됩니다. (크리에이티브 모드 제외)</dark_gray>",
            "<dark_gray>PDC 서명이 붙은 RoyCore 전용 아이템</dark_gray>"
    );
    private static final List<String> DEFAULT_TOWN_LORE = List.of(
            "<gray>우클릭하면 현재 위치와 마을을 잇는 양방향 포탈을 엽니다.</gray>",
            "<gray>누구나 양쪽 포탈에 들어가 이동할 수 있습니다.</gray>",
            "<dark_gray>개인당 1개만 소지할 수 있으며, 사용해도 사라지지 않습니다.</dark_gray>",
            "<dark_gray>PDC 서명이 붙은 RoyCore 전용 아이템</dark_gray>"
    );

    private final RoyCorePlugin plugin;
    private final NamespacedKey scrollRecipeKey;
    private final NamespacedKey townPortalRecipeKey;

    // ---- scroll item settings ----
    private Material scrollMaterial = Material.FILLED_MAP;
    /** 1.2.1: true면 귀환 주문서를 코드로 그린 FILLED_MAP(커스텀 지도)으로 만듭니다. */
    private boolean scrollCustomMap = true;
    private String scrollDisplayName = "<gradient:#7f5af0:#2cb67d><bold>귀환 주문서</bold></gradient>";
    private List<String> scrollLore = DEFAULT_SCROLL_LORE;
    private boolean scrollGlow = true;
    private int scrollCustomModelData = -1;
    private int scrollMaxStackSize = 16;
    private boolean scrollConsumeOnUse = true;
    // 1.4.0: 조합(제작) 불가 — 상점 구매 전용. craft-enabled: false(기본)면 조합 레시피를 등록하지 않고 기존 레시피도 제거합니다.
    private boolean scrollCraftEnabled = false;
    private boolean scrollRecipeEnabled = false;
    private List<String> scrollShape = List.of("PEP", "EOE", "PEP");
    private Map<Character, Material> scrollIngredients = new LinkedHashMap<>();
    private int scrollResultAmount = 1;

    // ---- town portal item settings ----
    private Material townPortalMaterial = Material.ENDER_EYE;
    private String townPortalDisplayName = "<gradient:#5b21b6:#c084fc><bold>마을 포탈</bold></gradient>";
    private List<String> townPortalLore = DEFAULT_TOWN_LORE;
    private boolean townPortalGlow = true;
    private int townPortalCustomModelData = -1;
    private int townPortalMaxStackSize = 1;
    private boolean townPortalConsumeOnUse = false;
    private int townPortalMaxPerPlayer = 1;
    // 1.4.0: 조합(제작) 불가 — 상점 구매 전용. craft-enabled: false(기본)면 조합 레시피를 등록하지 않고 기존 레시피도 제거합니다.
    private boolean townPortalCraftEnabled = false;
    private boolean townPortalRecipeEnabled = false;
    private List<String> townPortalShape = List.of("GDG", "DOD", "GDG");
    private Map<Character, Material> townPortalIngredients = new LinkedHashMap<>();
    private int townPortalResultAmount = 1;

    public PortalItemFactory(RoyCorePlugin plugin) {
        this.plugin = plugin;
        this.scrollRecipeKey = new NamespacedKey(plugin, "portal_item");
        this.townPortalRecipeKey = new NamespacedKey(plugin, "town_portal_recipe");
    }

    public void reloadSettings() {
        var cfg = plugin.configManager();

        // 1.2.1: portal.scroll.custom-map: true(기본)면 재질을 FILLED_MAP으로 고정하고
        //        코드로 그린 귀환 주문서 지도(MapView)를 붙입니다. false면 config의 material을 그대로 사용합니다.
        scrollCustomMap = cfg.getBoolean("portal.scroll.custom-map", true);
        int configuredStack = Math.max(1, Math.min(64, cfg.getInt("portal.scroll.max-stack-size", 16)));
        if (scrollCustomMap) {
            scrollMaterial = Material.FILLED_MAP;
            // 지도 아이템은 겹칠 수 없으므로 스택 크기는 항상 1입니다.
            scrollMaxStackSize = 1;
        } else {
            Material scrollMat = cfg.getMaterial("portal.scroll.material", Material.PAPER);
            if (scrollMat.isAir() || !scrollMat.isItem()) {
                plugin.getLogger().warning("portal.scroll.material이 아이템이 아니어서 PAPER로 대체합니다: " + scrollMat);
                scrollMat = Material.PAPER;
            }
            scrollMaterial = scrollMat;
            scrollMaxStackSize = configuredStack;
        }
        scrollDisplayName = cfg.getString("portal.scroll.display-name", scrollDisplayName);
        List<String> scrollLoreCfg = cfg.getStringList("portal.scroll.lore");
        scrollLore = scrollLoreCfg.isEmpty() ? DEFAULT_SCROLL_LORE : List.copyOf(scrollLoreCfg);
        scrollGlow = cfg.getBoolean("portal.scroll.glow", true);
        scrollCustomModelData = cfg.getInt("portal.scroll.custom-model-data", -1);
        scrollConsumeOnUse = cfg.getBoolean("portal.scroll.consume-on-use", true);
        scrollCraftEnabled = cfg.getBoolean("portal.scroll.craft-enabled", false);
        scrollRecipeEnabled = cfg.getBoolean("portal.scroll.recipe.enabled", false);
        scrollShape = readShape(cfg.getStringList("portal.scroll.recipe.shape"), List.of("PEP", "EOE", "PEP"));
        scrollResultAmount = Math.max(1, Math.min(64, cfg.getInt("portal.scroll.recipe.result-amount", 1)));
        scrollIngredients = readIngredients("portal.scroll.recipe.ingredients", Map.of(
                'P', Material.ENDER_PEARL,
                'E', Material.AMETHYST_SHARD,
                'O', Material.ENDER_EYE
        ));

        Material townMat = cfg.getMaterial("portal.town-portal.material", Material.ENDER_EYE);
        if (townMat.isAir() || !townMat.isItem()) {
            plugin.getLogger().warning("portal.town-portal.material이 아이템이 아니어서 ENDER_EYE로 대체합니다: " + townMat);
            townMat = Material.ENDER_EYE;
        }
        townPortalMaterial = townMat;
        townPortalDisplayName = cfg.getString("portal.town-portal.display-name", townPortalDisplayName);
        List<String> townLoreCfg = cfg.getStringList("portal.town-portal.lore");
        townPortalLore = townLoreCfg.isEmpty() ? DEFAULT_TOWN_LORE : List.copyOf(townLoreCfg);
        townPortalGlow = cfg.getBoolean("portal.town-portal.glow", true);
        townPortalCustomModelData = cfg.getInt("portal.town-portal.custom-model-data", -1);
        townPortalMaxStackSize = Math.max(1, Math.min(64, cfg.getInt("portal.town-portal.max-stack-size", 1)));
        townPortalConsumeOnUse = cfg.getBoolean("portal.town-portal.consume-on-use", false);
        townPortalMaxPerPlayer = Math.max(1, cfg.getInt("portal.town-portal.max-per-player", 1));
        townPortalCraftEnabled = cfg.getBoolean("portal.town-portal.craft-enabled", false);
        townPortalRecipeEnabled = cfg.getBoolean("portal.town-portal.recipe.enabled", false);
        townPortalShape = readShape(cfg.getStringList("portal.town-portal.recipe.shape"), List.of("GDG", "DOD", "GDG"));
        townPortalResultAmount = Math.max(1, Math.min(64, cfg.getInt("portal.town-portal.recipe.result-amount", 1)));
        townPortalIngredients = readIngredients("portal.town-portal.recipe.ingredients", Map.of(
                'G', Material.GOLD_INGOT,
                'D', Material.DIAMOND,
                'O', Material.ENDER_EYE
        ));
    }

    private List<String> readShape(List<String> configured, List<String> fallback) {
        List<String> shape = new ArrayList<>();
        if (configured != null) {
            for (String row : configured) {
                if (row != null) {
                    shape.add(row.toUpperCase(Locale.ROOT));
                }
            }
        }
        return shape.isEmpty() ? fallback : shape;
    }

    private Map<Character, Material> readIngredients(String path, Map<Character, Material> fallback) {
        Map<Character, Material> result = new LinkedHashMap<>();
        ConfigurationSection section = plugin.configManager().raw().getConfigurationSection(path);
        if (section != null) {
            for (String key : section.getKeys(false)) {
                if (key.isEmpty()) {
                    continue;
                }
                char symbol = key.toUpperCase(Locale.ROOT).charAt(0);
                Material ingredient = Material.matchMaterial(String.valueOf(section.get(key)));
                if (ingredient == null || ingredient.isAir() || !ingredient.isItem()) {
                    plugin.getLogger().warning("조합 재료 '" + path + "." + key + "'가 올바른 아이템이 아닙니다: " + section.get(key));
                    continue;
                }
                result.put(symbol, ingredient);
            }
        }
        return result.isEmpty() ? new LinkedHashMap<>(fallback) : result;
    }

    // ------------------------------------------------------------------
    // Item checks / factories
    // ------------------------------------------------------------------

    /**
     * 1.2.1: 귀환 주문서 판별은 재질이 아니라 PDC 서명({@code roycore:portal_scroll = v1})으로 합니다.
     * 따라서 새 FILLED_MAP 주문서와 기존 1.1.0·1.2.0의 PAPER + PDC 주문서를 모두 인식합니다.
     */
    public boolean isScroll(ItemStack item) {
        return hasTag(item, plugin.getKeys().portalScroll());
    }

    public boolean isTownPortal(ItemStack item) {
        return hasTag(item, plugin.getKeys().townPortal());
    }

    private boolean hasTag(ItemStack item, NamespacedKey key) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        String tag = meta.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        return TAG_VERSION.equals(tag);
    }

    /** 1-time return scroll (귀환 주문서). 1.2.1 기본값은 코드로 그린 FILLED_MAP입니다. */
    public ItemStack createScroll(int amount) {
        boolean mapMode = scrollCustomMap;
        Material material = mapMode ? Material.FILLED_MAP : scrollMaterial;
        int stackAmount = mapMode ? 1 : Math.max(1, amount);
        ItemStack item = ItemUtil.create(
                material,
                stackAmount,
                scrollDisplayName,
                scrollLore,
                scrollGlow,
                scrollCustomModelData,
                false,
                Map.of()
        );
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(plugin.getKeys().portalScroll(), PersistentDataType.STRING, TAG_VERSION);
            if (mapMode) {
                if (meta instanceof MapMeta mapMeta) {
                    ReturnScrollMapManager mapManager = plugin.getReturnScrollMapManager();
                    MapView view = mapManager == null ? null : mapManager.mapView();
                    if (view != null) {
                        mapMeta.setMapView(view);
                    } else {
                        plugin.getLogger().warning("귀환 주문서 맵이 아직 준비되지 않아 빈 지도로 생성했습니다. (월드 로드 후 /roycore reload)");
                    }
                }
            } else {
                meta.setMaxStackSize(scrollMaxStackSize);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    public List<ItemStack> createScrolls(int totalAmount) {
        return ItemUtil.splitStack(createScroll(1), totalAmount, scrollMaxStackSize);
    }

    /** Reusable personal town portal item (마을 포탈). Max stack size is forced to 1. */
    public ItemStack createTownPortal() {
        ItemStack item = ItemUtil.create(
                townPortalMaterial,
                1,
                townPortalDisplayName,
                townPortalLore,
                townPortalGlow,
                townPortalCustomModelData,
                false,
                Map.of()
        );
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(plugin.getKeys().townPortal(), PersistentDataType.STRING, TAG_VERSION);
            meta.setMaxStackSize(1);
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean scrollConsumeOnUse() {
        return scrollConsumeOnUse;
    }

    public boolean townPortalConsumeOnUse() {
        return townPortalConsumeOnUse;
    }

    public int townPortalMaxPerPlayer() {
        return townPortalMaxPerPlayer;
    }

    public int scrollMaxStackSize() {
        return scrollMaxStackSize;
    }

    /** 1.2.1: 귀환 주문서가 커스텀 FILLED_MAP 모드인지 여부. */
    public boolean scrollCustomMap() {
        return scrollCustomMap;
    }

    // ------------------------------------------------------------------
    // Personal possession limit (inventory + offhand + cursor)
    // ------------------------------------------------------------------

    public int countTownPortals(Player player) {
        if (player == null) {
            return 0;
        }
        int count = 0;
        PlayerInventory inv = player.getInventory();
        for (ItemStack stack : inv.getStorageContents()) {
            if (isTownPortal(stack)) {
                count += Math.max(1, stack.getAmount());
            }
        }
        ItemStack offhand = inv.getItemInOffHand();
        if (isTownPortal(offhand)) {
            count += Math.max(1, offhand.getAmount());
        }
        ItemStack cursor = player.getItemOnCursor();
        if (isTownPortal(cursor)) {
            count += Math.max(1, cursor.getAmount());
        }
        return count;
    }

    /** True when the player already holds the personal limit (default 1) of town portals. */
    public boolean hasTownPortal(Player player) {
        return countTownPortals(player) >= townPortalMaxPerPlayer;
    }

    // ------------------------------------------------------------------
    // Recipes
    // ------------------------------------------------------------------

    /** 1.4.0: 귀환 주문서 조합 가능 여부 (craft-enabled && recipe.enabled, 기본 false = 상점 구매 전용). */
    public boolean isScrollCraftEnabled() {
        return scrollCraftEnabled && scrollRecipeEnabled;
    }

    /** 1.4.0: 마을 포탈 조합 가능 여부 (craft-enabled && recipe.enabled, 기본 false = 상점 구매 전용). */
    public boolean isTownPortalCraftEnabled() {
        return townPortalCraftEnabled && townPortalRecipeEnabled;
    }

    public void registerRecipes() {
        // 먼저 기존에 등록된 레시피를 정리합니다(과거 버전에서 등록된 키 포함 — 조합이 꺼지면 즉시 제거).
        unregisterRecipes();
        registerOne(scrollRecipeKey, isScrollCraftEnabled(), "귀환 주문서", scrollShape, scrollIngredients, scrollResultAmount,
                () -> createScroll(scrollResultAmount));
        registerOne(townPortalRecipeKey, isTownPortalCraftEnabled(), "마을 포탈", townPortalShape, townPortalIngredients, townPortalResultAmount,
                this::createTownPortal);
    }

    private void registerOne(
            NamespacedKey key,
            boolean enabled,
            String label,
            List<String> shape,
            Map<Character, Material> ingredients,
            int resultAmount,
            Supplier<ItemStack> resultSupplier
    ) {
        if (!enabled) {
            return;
        }
        if (!validateRecipe(shape, ingredients)) {
            plugin.getLogger().warning(label + " 조합법 설정이 올바르지 않아 조합법을 등록하지 않았습니다. config.yml을 확인하세요.");
            return;
        }
        try {
            ItemStack result = resultSupplier.get();
            ShapedRecipe recipe = new ShapedRecipe(key, result);
            recipe.shape(shape.toArray(String[]::new));
            for (Map.Entry<Character, Material> entry : ingredients.entrySet()) {
                boolean used = shape.stream().anyMatch(row -> row.indexOf(entry.getKey()) >= 0);
                if (used) {
                    recipe.setIngredient(entry.getKey(), entry.getValue());
                }
            }
            boolean added = Bukkit.addRecipe(recipe);
            if (!added) {
                plugin.getLogger().warning(label + " 조합법을 Bukkit에 등록하지 못했습니다(이미 같은 이름의 레시피가 있을 수 있음). key=" + key);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning(label + " 조합법 등록 중 오류: " + ex.getMessage());
        }
    }

    public void unregisterRecipes() {
        for (NamespacedKey key : new NamespacedKey[]{scrollRecipeKey, townPortalRecipeKey}) {
            try {
                Bukkit.removeRecipe(key);
            } catch (RuntimeException ignored) {
                // 아직 등록되지 않은 경우 등은 무시합니다.
            }
        }
    }

    private static boolean validateRecipe(List<String> shape, Map<Character, Material> ingredients) {
        if (shape == null || shape.size() < 1 || shape.size() > 3) {
            return false;
        }
        int width = -1;
        for (String row : shape) {
            if (row == null || row.isEmpty() || row.length() > 3) {
                return false;
            }
            if (width < 0) {
                width = row.length();
            } else if (row.length() != width) {
                return false;
            }
        }
        for (String row : shape) {
            for (int i = 0; i < row.length(); i++) {
                char symbol = row.charAt(i);
                if (symbol != ' ' && !ingredients.containsKey(symbol)) {
                    return false;
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------
    // 1.0.0 compatibility aliases (the old portal item is now the scroll)
    // ------------------------------------------------------------------

    /** @deprecated use {@link #isScroll(ItemStack)}. */
    @Deprecated
    public boolean isPortalItem(ItemStack item) {
        return isScroll(item);
    }

    /** @deprecated use {@link #createScroll(int)}. */
    @Deprecated
    public ItemStack createPortalItem(int amount) {
        return createScroll(amount);
    }

    /** @deprecated use {@link #createScrolls(int)}. */
    @Deprecated
    public List<ItemStack> createPortalItems(int totalAmount) {
        return createScrolls(totalAmount);
    }

    /** @deprecated use {@link #registerRecipes()}. */
    @Deprecated
    public void registerRecipe() {
        registerRecipes();
    }

    /** @deprecated use {@link #unregisterRecipes()}. */
    @Deprecated
    public void unregisterRecipe() {
        unregisterRecipes();
    }
}
