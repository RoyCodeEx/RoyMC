package com.roy.royrpg.enchants;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * 특수 인챈트 북(0.2.0: ENCHANTED_BOOK 아이콘 + 인챈트 글로우 + PDC)과 장비의 특수 인챈트 PDC 관리. (0.3.0: 특수 인챈트 20종)
 * 0.1.0에 발급된 일반 BOOK + PDC 태그 북도 parseBook에서 그대로 인식합니다(하위 호환).
 * 007 §2-1: 획득은 출석 코인 상점 전용, 모루 합성 1회용 소멸.
 */
public final class EnchantBookService {
    private final RoyRPGPlugin plugin;
    private final NamespacedKey bookKey;
    private final NamespacedKey enchantKey;

    public EnchantBookService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
        this.bookKey = plugin.key("skill_book");
        this.enchantKey = plugin.key("enchants");
    }

    public NamespacedKey bookKey() {
        return bookKey;
    }

    public NamespacedKey enchantKey() {
        return enchantKey;
    }

    /** 0.2.0: ENCHANTED_BOOK 아이콘의 특수 인챈트 북 1권. ENCHANTED_BOOK은 최대 스택 1이라 항상 단품입니다. */
    public ItemStack createBook(SpecialEnchant enchant) {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK, 1);
        ItemMeta meta = book.getItemMeta();
        if (meta == null) {
            return book;
        }
        meta.displayName(Msg.parse(plugin.getConfig().getString("messages.enchant-book-name",
                "<gradient:#2cb67d:#7f5af0><bold>특수 인챈트 북 · {enchant}</bold></gradient>"),
                Map.of("enchant", enchant.displayName())));
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.parse("<gray>" + enchant.description() + "</gray>", Map.of()));
        lore.add(Msg.parse("<dark_gray>적용 대상: " + enchant.slots() + "</dark_gray>", Map.of()));
        lore.add(Msg.parse("<dark_gray>모루에서 장비 + 이 책을 합성하세요.</dark_gray>", Map.of()));
        lore.add(Msg.parse("<yellow>1회용 · 출석 상점 전용</yellow>", Map.of()));
        meta.lore(lore);
        meta.setEnchantmentGlintOverride(Boolean.TRUE);
        meta.getPersistentDataContainer().set(bookKey, PersistentDataType.STRING, enchant.id());
        book.setItemMeta(meta);
        return book;
    }

    /** 여러 권은 스택하지 않고 단품(최대 스택 1) 목록으로 만듭니다. */
    public List<ItemStack> createBooks(SpecialEnchant enchant, int amount) {
        int count = Math.max(1, Math.min(64, amount));
        List<ItemStack> books = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            books.add(createBook(enchant));
        }
        return books;
    }

    /** 특수 인챈트 북 여부. 0.2.0 ENCHANTED_BOOK과 0.1.0 구형 BOOK 모두 PDC(royrpg:skill_book)로 판별합니다. */
    public boolean isSpecialBook(ItemStack item) {
        return parseBook(item) != null;
    }

    public SpecialEnchant parseBook(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        Material type = item.getType();
        if (type != Material.ENCHANTED_BOOK && type != Material.BOOK) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        String id = meta.getPersistentDataContainer().get(bookKey, PersistentDataType.STRING);
        return SpecialEnchant.fromId(id);
    }

    public EnumSet<SpecialEnchant> enchantsOn(ItemStack item) {
        EnumSet<SpecialEnchant> set = EnumSet.noneOf(SpecialEnchant.class);
        if (item == null || !item.hasItemMeta()) {
            return set;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return set;
        }
        String csv = meta.getPersistentDataContainer().get(enchantKey, PersistentDataType.STRING);
        if (csv == null || csv.isBlank()) {
            return set;
        }
        for (String part : csv.split(",")) {
            SpecialEnchant enchant = SpecialEnchant.fromId(part);
            if (enchant != null) {
                set.add(enchant);
            }
        }
        return set;
    }

    public boolean hasEnchant(ItemStack item, SpecialEnchant enchant) {
        return enchant != null && enchantsOn(item).contains(enchant);
    }

    /** Adds the enchant PDC, lore line and glint to a clone of {@code target}. */
    public ItemStack withEnchant(ItemStack target, SpecialEnchant enchant) {
        ItemStack result = target.clone();
        ItemMeta meta = result.getItemMeta();
        if (meta == null) {
            return result;
        }
        EnumSet<SpecialEnchant> set = enchantsOn(result);
        set.add(enchant);
        StringBuilder csv = new StringBuilder();
        for (SpecialEnchant e : set) {
            if (!csv.isEmpty()) {
                csv.append(',');
            }
            csv.append(e.id());
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(enchantKey, PersistentDataType.STRING, csv.toString());
        List<Component> lore = new ArrayList<>();
        List<Component> existing = meta.lore();
        if (existing != null) {
            lore.addAll(existing);
        }
        lore.add(Msg.parse("<light_purple>✦ " + enchant.displayName() + "</light_purple> <dark_gray>· 특수 인챈트</dark_gray>", Map.of()));
        meta.lore(lore);
        meta.setEnchantmentGlintOverride(Boolean.TRUE);
        result.setItemMeta(meta);
        return result;
    }

    public int triggerCount(EnumSet<SpecialEnchant> set) {
        int count = 0;
        for (SpecialEnchant enchant : set) {
            if (enchant.isTrigger()) {
                count++;
            }
        }
        return count;
    }

    /**
     * 0.3.0 상호 배타 쌍.
     * <ul>
     *   <li>{@code 급소(vital_point)} ↔ {@code 견인(pull)} — 항상 배타</li>
     *   <li>{@code 신속(speed)} ↔ {@code 2단 점프(double_jump)} / {@code 착지 충격파(landing_shockwave)} —
     *       {@code enchants.allow-speed-with-double-jump: false}(기본)일 때만 배타.
     *       true로 바꾸면 모루 합성에서 함께 붙일 수 있습니다(이미 붙은 장비는 그대로 유지).</li>
     * </ul>
     */
    public boolean conflicts(SpecialEnchant candidate, EnumSet<SpecialEnchant> existing) {
        if (candidate == null || existing == null || existing.isEmpty()) {
            return false;
        }
        if (candidate == SpecialEnchant.VITAL_POINT && existing.contains(SpecialEnchant.PULL)) {
            return true;
        }
        if (candidate == SpecialEnchant.PULL && existing.contains(SpecialEnchant.VITAL_POINT)) {
            return true;
        }
        if (!plugin.rpgConfig().allowSpeedWithDoubleJump()) {
            if (candidate == SpecialEnchant.SPEED
                    && (existing.contains(SpecialEnchant.DOUBLE_JUMP) || existing.contains(SpecialEnchant.LANDING_SHOCKWAVE))) {
                return true;
            }
            if ((candidate == SpecialEnchant.DOUBLE_JUMP || candidate == SpecialEnchant.LANDING_SHOCKWAVE)
                    && existing.contains(SpecialEnchant.SPEED)) {
                return true;
            }
        }
        return false;
    }
}
