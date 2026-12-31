package com.roy.royrpg.armor;

import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;

/**
 * 0.15.0 전설 방어구 4부위 정의 — 단일 부위 스펙은 <b>네더라이트 방어구와 동일</b>합니다.
 *
 * <table>
 *   <caption>부위별 스펙</caption>
 *   <tr><th>부위</th><th>방어력</th><th>강인함</th><th>제작 원본(다이아 방어구)</th></tr>
 *   <tr><td>helmet (투구)</td><td>3</td><td>3.0</td><td>DIAMOND_HELMET</td></tr>
 *   <tr><td>chestplate (흉갑)</td><td>8</td><td>3.0</td><td>DIAMOND_CHESTPLATE</td></tr>
 *   <tr><td>leggings (레깅스)</td><td>6</td><td>3.0</td><td>DIAMOND_LEGGINGS</td></tr>
 *   <tr><td>boots (부츠)</td><td>3</td><td>3.0</td><td>DIAMOND_BOOTS</td></tr>
 * </table>
 *
 * <p>1~2부위만 섞어 입어도 바닐라 밸런스를 깨지 않도록 재료는 NETHERITE_* 를 그대로 쓰고,
 * attribute_modifiers 만 위 표값으로 명시합니다(네더라이트 기본값과 동일).</p>
 */
public enum ArmorSlot {
    HELMET("helmet", "투구", EquipmentSlot.HEAD, EquipmentSlotGroup.HEAD,
            Material.DIAMOND_HELMET, Material.NETHERITE_HELMET, 3.0, 3.0, 407, 3),
    CHESTPLATE("chestplate", "흉갑", EquipmentSlot.CHEST, EquipmentSlotGroup.CHEST,
            Material.DIAMOND_CHESTPLATE, Material.NETHERITE_CHESTPLATE, 8.0, 3.0, 592, 2),
    LEGGINGS("leggings", "레깅스", EquipmentSlot.LEGS, EquipmentSlotGroup.LEGS,
            Material.DIAMOND_LEGGINGS, Material.NETHERITE_LEGGINGS, 6.0, 3.0, 555, 1),
    BOOTS("boots", "부츠", EquipmentSlot.FEET, EquipmentSlotGroup.FEET,
            Material.DIAMOND_BOOTS, Material.NETHERITE_BOOTS, 3.0, 3.0, 481, 0);

    private final String id;
    private final String label;
    private final EquipmentSlot equipmentSlot;
    private final EquipmentSlotGroup slotGroup;
    private final Material diamondMaterial;
    private final Material material;
    private final double defense;
    private final double toughness;
    private final int durability;
    /** PlayerInventory.getArmorContents() 배열 인덱스 (0 boots · 1 leggings · 2 chestplate · 3 helmet). */
    private final int armorContentsIndex;

    ArmorSlot(String id, String label, EquipmentSlot equipmentSlot, EquipmentSlotGroup slotGroup,
              Material diamondMaterial, Material material, double defense, double toughness,
              int durability, int armorContentsIndex) {
        this.id = id;
        this.label = label;
        this.equipmentSlot = equipmentSlot;
        this.slotGroup = slotGroup;
        this.diamondMaterial = diamondMaterial;
        this.material = material;
        this.defense = defense;
        this.toughness = toughness;
        this.durability = durability;
        this.armorContentsIndex = armorContentsIndex;
    }

    /** 부위 ID (helmet | chestplate | leggings | boots) — PDC · item_model · equippable slot 값. */
    public String id() {
        return id;
    }

    /** 한글 부위 이름 (투구·흉갑·레깅스·부츠). */
    public String label() {
        return label;
    }

    /** equippable 컴포넌트 slot. */
    public EquipmentSlot equipmentSlot() {
        return equipmentSlot;
    }

    /** 아이템 attribute_modifiers 의 장착 슬롯 그룹. */
    public EquipmentSlotGroup slotGroup() {
        return slotGroup;
    }

    /** 제작 재료가 되는 다이아몬드 방어구. */
    public Material diamondMaterial() {
        return diamondMaterial;
    }

    /** 전설 방어구의 기본 재료 (네더라이트 방어구). */
    public Material material() {
        return material;
    }

    /** 네더라이트와 동일한 방어력. */
    public double defense() {
        return defense;
    }

    /** 네더라이트와 동일한 강인함 (3.0). */
    public double toughness() {
        return toughness;
    }

    /** 네더라이트와 동일한 내구도. */
    public int durability() {
        return durability;
    }

    /** getArmorContents() 배열 인덱스 (0 boots · 1 leggings · 2 chestplate · 3 helmet). */
    public int armorContentsIndex() {
        return armorContentsIndex;
    }

    /**
     * PlayerInventory.getItem(int) 인덱스 — 36 boots · 37 leggings · 38 chestplate · 39 helmet.
     * (0~35 보관+핫바 · 40 보조손)
     */
    public int inventoryIndex() {
        return 36 + armorContentsIndex;
    }

    public static ArmorSlot byIdOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        for (ArmorSlot slot : values()) {
            if (slot.id.equals(lower)) {
                return slot;
            }
        }
        return null;
    }

    /** 한글·별칭 포함 해석 (투구/헬멧/helmet …). */
    public static ArmorSlot resolveAlias(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "helmet", "helm", "head", "투구", "헬멧" -> HELMET;
            case "chestplate", "chest", "흉갑", "갑옷" -> CHESTPLATE;
            case "leggings", "legs", "레깅스", "바지" -> LEGGINGS;
            case "boots", "feet", "boot", "부츠", "신발" -> BOOTS;
            default -> null;
        };
    }

    public static ArmorSlot random() {
        ArmorSlot[] all = values();
        return all[ThreadLocalRandom.current().nextInt(all.length)];
    }
}
