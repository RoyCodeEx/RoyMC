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
    private Material scrollMaterial = Material.PAPER;
    private String scrollDisplayName = "<gradient:#7f5af0:#2cb67d><bold>귀환 주문서</bold></gradient>";
    private List<String> scrollLore = DEFAULT_SCROLL_LORE;
    private boolean scrollGlow = true;
    private int scrollCustomModelData = -1;
    private int scrollMaxStackSize = 16;
    private boolean scrollConsumeOnUse = true;
    private boolean scrollRecipeEnabled = true;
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
    private boolean townPortalRecipeEnabled = true;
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

        Material scrollMat = cfg.getMaterial("portal.scroll.material", Material.PAPER);
        if (scrollMat.isAir() || !scrollMat.isItem()) {
            plugin.getLogger().warning("portal.scroll.material이 아이템이 아니어서 PAPER로 대체합니다: " + scrollMat);
            scrollMat = Material.PAPER;
        }
        scrollMaterial = scrollMat;
        scrollDisplayName = cfg.getString("portal.scroll.display-name", scrollDisplayName);
        List<String> scrollLoreCfg = cfg.getStringList("portal.scroll.lore");
        scrollLore = scrollLoreCfg.isEmpty() ? DEFAULT_SCROLL_LORE : List.copyOf(scrollLoreCfg);
        scrollGlow = cfg.getBoolean("portal.scroll.glow", true);
        scrollCustomModelData = cfg.getInt("portal.scroll.custom-model-data", -1);
        scrollMaxStackSize = Math.max(1, Math.min(64, cfg.getInt("portal.scroll.max-stack-size", 16)));
        scrollConsumeOnUse = cfg.getBoolean("portal.scroll.consume-on-use", true);
        scrollRecipeEnabled = cfg.getBoolean("portal.scroll.recipe.enabled", true);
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
        townPortalRecipeEnabled = cfg.getBoolean("portal.town-portal.recipe.enabled", true);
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

    /** 1-time return scroll (귀환 주문서). */
    public ItemStack createScroll(int amount) {
        ItemStack item = ItemUtil.create(
                scrollMaterial,
                amount,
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
            meta.setMaxStackSize(scrollMaxStackSize);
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

    public void registerRecipes() {
        unregisterRecipes();
        registerOne(scrollRecipeKey, scrollRecipeEnabled, "귀환 주문서", scrollShape, scrollIngredients, scrollResultAmount,
                () -> createScroll(scrollResultAmount));
        registerOne(townPortalRecipeKey, townPortalRecipeEnabled, "마을 포탈", townPortalShape, townPortalIngredients, townPortalResultAmount,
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
