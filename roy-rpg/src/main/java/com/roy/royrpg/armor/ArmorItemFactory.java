package com.roy.royrpg.armor;

import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.ego.EgoItemFactory;
import com.roy.royrpg.ego.EgoWeapon;
import com.roy.royrpg.util.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * 0.15.0 전설 방어구 4세트 x 4부위 = 16종 아이템 팩토리.
 *
 * <p>모든 PDC 키는 {@code roymc:} 네임스페이스입니다.</p>
 * <ul>
 *   <li>{@code roymc:armor_set} — {@code flame | earth | storm | frost}</li>
 *   <li>{@code roymc:armor_slot} — {@code helmet | chestplate | leggings | boots}</li>
 *   <li>{@code roymc:armor_uid} — 아이템 고유 UUID (STRING)</li>
 *   <li>{@code roymc:armor_item} — {@code "legendary"} (전설 방어구 서명)</li>
 * </ul>
 *
 * <p>컴포넌트: {@code item_model = roymc:{set}_{slot}} · 바닐라 공식 {@code equippable}
 * ({@code slot = head|chest|legs|feet}, {@code asset_id = roymc:{set}}) ·
 * {@code attribute_modifiers} = 네더라이트와 동일(방어력 3/8/6/3 · 강인함 3.0).</p>
 */
public final class ArmorItemFactory {
    public static final String NS = "roymc";

    public static final NamespacedKey PDC_ARMOR_SET = new NamespacedKey(NS, "armor_set");
    public static final NamespacedKey PDC_ARMOR_SLOT = new NamespacedKey(NS, "armor_slot");
    public static final NamespacedKey PDC_ARMOR_UID = new NamespacedKey(NS, "armor_uid");
    public static final NamespacedKey PDC_ARMOR_ITEM = new NamespacedKey(NS, "armor_item");

    public static final String ITEM_KIND_LEGENDARY = "legendary";

    /** 아이템 attribute_modifiers 키 (방어력 · 강인함). */
    public static final NamespacedKey MODIFIER_DEFENSE = new NamespacedKey("royrpg", "legendary_armor_defense");
    public static final NamespacedKey MODIFIER_TOUGHNESS = new NamespacedKey("royrpg", "legendary_armor_toughness");

    private static final String SEPARATOR = "<dark_gray>──────────────────</dark_gray>";

    private final RoyRPGPlugin plugin;

    public ArmorItemFactory(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    private RpgConfig cfg() {
        return plugin.rpgConfig();
    }

    // ------------------------------------------------------------------
    // 이름
    // ------------------------------------------------------------------

    /** 색 입힌 부위 이름 — "염화의 투구" (그라데이션 · 굵게). */
    public static String pieceDisplayName(LegendaryArmorSet set, ArmorSlot slot) {
        return set.displayNameMini().replace("갑옷", slot.label());
    }

    /** 색 없는 부위 이름 — "염화의 투구". */
    public static String piecePlainName(LegendaryArmorSet set, ArmorSlot slot) {
        return set.displayName().replace("갑옷", slot.label());
    }

    /** item_model 키 — roymc:{set}_{slot}. */
    public static String itemModelKey(LegendaryArmorSet set, ArmorSlot slot) {
        return "roymc:" + set.id() + "_" + slot.id();
    }

    /** equippable asset_id — roymc:{set} (assets/roymc/equipment/{set}.json). */
    public static String assetId(LegendaryArmorSet set) {
        return "roymc:" + set.id();
    }

    // ------------------------------------------------------------------
    // 생성
    // ------------------------------------------------------------------

    /** 전설 방어구 1부위 생성 (새 armor_uid). */
    public ItemStack create(LegendaryArmorSet set, ArmorSlot slot) {
        return create(set, slot, UUID.randomUUID());
    }

    /** 전설 방어구 1부위 생성 (armor_uid 지정). */
    public ItemStack create(LegendaryArmorSet set, ArmorSlot slot, UUID armorUid) {
        LegendaryArmorSet s = set == null ? LegendaryArmorSet.FLAME : set;
        ArmorSlot sl = slot == null ? ArmorSlot.HELMET : slot;
        UUID uid = armorUid == null ? UUID.randomUUID() : armorUid;

        String displayName = pieceDisplayName(s, sl);
        List<String> lore = buildLore(s, sl);
        ItemStack item = ItemUtil.create(sl.material(), 1, displayName, lore, false, -1, false, Map.of());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        pdc(meta).set(PDC_ARMOR_ITEM, PersistentDataType.STRING, ITEM_KIND_LEGENDARY);
        pdc(meta).set(PDC_ARMOR_SET, PersistentDataType.STRING, s.id());
        pdc(meta).set(PDC_ARMOR_SLOT, PersistentDataType.STRING, sl.id());
        pdc(meta).set(PDC_ARMOR_UID, PersistentDataType.STRING, uid.toString());
        if (meta instanceof Damageable damageable) {
            damageable.setDamage(0);
        }
        NamespacedKey modelKey = NamespacedKey.fromString(itemModelKey(s, sl));
        if (modelKey != null) {
            meta.setItemModel(modelKey);
        }
        applyAttributes(meta, sl);
        item.setItemMeta(meta);
        applyEquippable(item, s, sl);
        return item;
    }

    /** 방어력·강인함 attribute_modifiers — 네더라이트 기본값을 지우고 명시 값으로 고정합니다. */
    private static void applyAttributes(ItemMeta meta, ArmorSlot slot) {
        try {
            meta.removeAttributeModifier(Attribute.ARMOR);
        } catch (RuntimeException ignored) {
            // 무시
        }
        try {
            meta.removeAttributeModifier(Attribute.ARMOR_TOUGHNESS);
        } catch (RuntimeException ignored) {
            // 무시
        }
        meta.addAttributeModifier(Attribute.ARMOR, new AttributeModifier(
                MODIFIER_DEFENSE, slot.defense(), AttributeModifier.Operation.ADD_NUMBER, slot.slotGroup()));
        meta.addAttributeModifier(Attribute.ARMOR_TOUGHNESS, new AttributeModifier(
                MODIFIER_TOUGHNESS, slot.toughness(), AttributeModifier.Operation.ADD_NUMBER, slot.slotGroup()));
    }

    /** 바닐라 공식 equippable 컴포넌트 (slot · asset_id roymc:{set} · 바닐라 갑옷과 같은 기본 동작). */
    private static void applyEquippable(ItemStack item, LegendaryArmorSet set, ArmorSlot slot) {
        try {
            Equippable equippable = Equippable.equippable(slot.equipmentSlot())
                    .assetId(Key.key(NS, set.id()))
                    .equipSound(Key.key("minecraft", "item.armor.equip_netherite"))
                    .damageOnHurt(true)
                    .dispensable(true)
                    .swappable(true)
                    .equipOnInteract(false)
                    .canBeSheared(false)
                    .build();
            item.setData(DataComponentTypes.EQUIPPABLE, equippable);
        } catch (RuntimeException ex) {
            // 26.3 Paper API 가 아니거나 실패해도 재료(네더라이트)의 기본 equippable 로 동작합니다.
        }
    }

    private List<String> buildLore(LegendaryArmorSet set, ArmorSlot slot) {
        RpgConfig c = cfg();
        int fragCost = c.armorCraftFragmentCost();
        int matCost = c.armorCraftMaterialCost();
        String egoPlain = linkedEgoPlainName(set);
        List<String> lore = new ArrayList<>();
        lore.add("<gold>등급: <bold>전설</bold></gold>");
        lore.add("<dark_gray>전설 방어구 · " + set.displayName() + " · " + slot.label() + "</dark_gray>");
        lore.add("<gray>방어력: <white>+" + EgoItemFactory.trimNumber(slot.defense())
                + "</white> · 강인함: <white>+" + EgoItemFactory.trimNumber(slot.toughness())
                + "</white> <dark_gray>(네더라이트와 동일)</dark_gray></gray>");
        lore.add("<gray>내구도: <white>" + slot.durability() + "</white></gray>");
        lore.add(SEPARATOR);
        lore.add("<gold><bold>세트 효과</bold></gold> <gray>(같은 세트를 부위별로 착용)</gray>");
        lore.add("<gray>2세트: <aqua>" + set.twoSetBonus() + "</aqua></gray>");
        lore.add("<gray>3세트: <aqua>" + set.threeSetBonus() + "</aqua></gray>");
        lore.add("<gold>4세트: <yellow>" + set.fourSetBonus() + "</yellow></gold>");
        lore.add("<gray>4세트 풀셋: <white>전용 오라 파티클</white> 발동</gray>");
        lore.add(SEPARATOR);
        lore.add("<gray>짝꿍 에고 무기: <white>" + egoPlain + "</white></gray>");
        lore.add("<gray>제작: 대장장이 <white>🛡️ 전설 방어구 공방</white> <dark_gray>(/royrpg armor)</dark_gray></gray>");
        lore.add("<gray>재료: <white>" + slot.label() + " 다이아 방어구 1개</white>"
                + (fragCost > 0 ? " + 에고 파편 <white>" + fragCost + "개</white>" : "")
                + (matCost > 0 ? " + " + set.materialName() + " <white>" + matCost + "개</white>" : "")
                + "</gray>");
        lore.add("<gray>제작 시 다이아 방어구의 <white>인챈트를 100% 승계</white>합니다.</gray>");
        lore.add("<dark_gray>PDC 서명이 붙은 RoyRPG 전설 방어구 (roymc:armor_set · roymc:armor_slot)</dark_gray>");
        return lore;
    }

    /** 짝꿍 에고 무기 평문 이름 — config 이름(색 제거), 없으면 기본값에서 기호 제거. */
    public String linkedEgoPlainName(LegendaryArmorSet set) {
        EgoWeapon def = set.linkedEgo();
        String raw = cfg().egoSwordName(def.id());
        String plain = raw == null || raw.isBlank() ? def.defaultName() : raw;
        String out = Msg.plain(Msg.parse(plain, Map.of())).trim();
        return out.isBlank() ? def.id() : out;
    }

    // ------------------------------------------------------------------
    // 인챈트 승계
    // ------------------------------------------------------------------

    /**
     * 다이아 방어구에 붙어 있던 모든 바닐라 인챈트(레벨 포함)를 새 전설 방어구로 그대로 복사합니다.
     *
     * @return 복사한 인챈트 개수
     */
    public int copyEnchantments(ItemStack from, ItemStack to) {
        if (from == null || to == null || from.getType().isAir() || to.getType().isAir()) {
            return 0;
        }
        ItemMeta fromMeta = from.getItemMeta();
        ItemMeta toMeta = to.getItemMeta();
        if (fromMeta == null || toMeta == null) {
            return 0;
        }
        Map<Enchantment, Integer> enchants = fromMeta.getEnchants();
        int copied = 0;
        for (Map.Entry<Enchantment, Integer> e : enchants.entrySet()) {
            if (e.getKey() == null || e.getValue() == null) {
                continue;
            }
            try {
                toMeta.addEnchant(e.getKey(), Math.max(1, e.getValue()), true);
                copied++;
            } catch (RuntimeException ignored) {
                // 알 수 없는 인챈트는 건너뜀
            }
        }
        if (copied > 0) {
            to.setItemMeta(toMeta);
        }
        return copied;
    }

    // ------------------------------------------------------------------
    // 판별 · 조회
    // ------------------------------------------------------------------

    private static PersistentDataContainer pdc(ItemMeta meta) {
        return meta.getPersistentDataContainer();
    }

    private static String rawString(ItemStack item, NamespacedKey key) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        try {
            return meta.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 전설 방어구(4세트 16종 중 하나)인지. */
    public boolean isLegendaryArmor(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        String kind = rawString(item, PDC_ARMOR_ITEM);
        if (!ITEM_KIND_LEGENDARY.equals(kind)) {
            return false;
        }
        return armorSet(item) != null && armorSlot(item) != null;
    }

    /** 아이템의 세트 (전설 방어구가 아니면 null). */
    public LegendaryArmorSet armorSet(ItemStack item) {
        return LegendaryArmorSet.byIdOrNull(rawString(item, PDC_ARMOR_SET));
    }

    /** 아이템의 부위 (전설 방어구가 아니면 null). */
    public ArmorSlot armorSlot(ItemStack item) {
        return ArmorSlot.byIdOrNull(rawString(item, PDC_ARMOR_SLOT));
    }

    /** 아이템의 armor_uid 문자열 (없으면 null). */
    public String armorUidRaw(ItemStack item) {
        return rawString(item, PDC_ARMOR_UID);
    }

    /** 지정 세트·부위의 전설 방어구인지. */
    public boolean isArmor(ItemStack item, LegendaryArmorSet set, ArmorSlot slot) {
        return isLegendaryArmor(item) && armorSet(item) == set && armorSlot(item) == slot;
    }

    /** 전설 방어구가 아닌 아이템(다이아 방어구 등)의 재료 확인용. */
    public static boolean isDiamondBase(ItemStack item, ArmorSlot slot) {
        return item != null && !item.getType().isAir() && slot != null && item.getType() == slot.diamondMaterial();
    }

    /** Material 이 전설 방어구 기본 재료(네더라이트)인지 — 디버그용. */
    public static boolean isArmorMaterial(Material material) {
        for (ArmorSlot slot : ArmorSlot.values()) {
            if (slot.material() == material) {
                return true;
            }
        }
        return false;
    }
}
