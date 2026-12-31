package com.roy.roymob.item;

import com.google.common.collect.ImmutableMultimap;
import com.roy.roymob.RoyMobPlugin;
import com.roy.roymob.boss.BossType;
import com.roy.roymob.config.MobConfig;
import com.roy.roymob.util.Msg;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * RoyMob 전용 강화재료 4종 아이템 팩토리.
 *
 * <ul>
 *   <li>염화의 핵 {@code ember_core} (ignis · 적염도)</li>
 *   <li>거신의 심장 {@code colossus_heart} (gigantos · 진천)</li>
 *   <li>뇌신의 정수 {@code storm_essence} (ragnar · 천뢰부)</li>
 *   <li>빙결의 결정 {@code frost_crystal} (nivea · 빙월궁)</li>
 * </ul>
 *
 * <p>PDC {@code roymc:mob_material} = 재료 ID · {@code item_model} = {@code roymc:<model>} (리소스팩 v2.3.0).</p>
 *
 * <p>0.2.0 — 보스 4종 전용 외형 장비(왕관/투구 · 염색 가죽 갑옷 · 전용 무기)를 생성합니다.
 * 모두 PDC {@code roymc:mob_equip} = {@code <bossId>:<part>} 로 서명되어 사망 드랍 목록에서 100% 식별·차단되며,
 * {@code attribute_modifiers} 를 비워 보스의 공격력·방어 스펙(동급 기본 스펙)을 바꾸지 않습니다.</p>
 */
public final class MobItemFactory {
    public static final String NS = "roymc";
    public static final NamespacedKey PDC_MOB_MATERIAL = new NamespacedKey(NS, "mob_material");
    /** 0.2.0 보스 외형 장비 표식 — 값 = "<bossId>:<head|chest|legs|feet|hand>". */
    public static final NamespacedKey PDC_MOB_EQUIP = new NamespacedKey(NS, "mob_equip");

    /** 보스 전용 왕관/투구 item_model (리소스팩 v2.4.0 items/boss_*.json). */
    public static final String MODEL_BOSS_CROWN_IGNIS = "roymc:boss_crown_ignis";
    public static final String MODEL_BOSS_HELM_GIGANTOS = "roymc:boss_helm_gigantos";
    public static final String MODEL_BOSS_CROWN_RAGNAR = "roymc:boss_crown_ragnar";
    public static final String MODEL_BOSS_CROWN_NIVEA = "roymc:boss_crown_nivea";

    /** 보스 전용 무기 item_model (v2.3.1 에고 무기 모델 재사용). */
    public static final String MODEL_BOSS_WEAPON_IGNIS = "roymc:ego_sword_01_t2";
    public static final String MODEL_BOSS_WEAPON_RAGNAR = "roymc:ego_thunder_axe_01_t2";
    public static final String MODEL_BOSS_WEAPON_NIVEA = "roymc:ego_frost_bow_01_t2";

    private final RoyMobPlugin plugin;
    private final MobConfig config;

    public MobItemFactory(RoyMobPlugin plugin, MobConfig config) {
        this.plugin = plugin;
        this.config = config;
    }

    /** 보스 ID로 그 보스의 전용 강화재료 {@code amount}개(1~64)를 만듭니다. 알 수 없는 보스면 null. */
    public ItemStack createMaterial(String bossId, int amount) {
        BossType type = BossType.byIdOrNull(bossId);
        if (type == null) {
            return null;
        }
        String materialId = config.bossMaterialId(type);
        Material material = config.materialMaterial(materialId);
        String name = config.materialName(materialId);
        String bossPlain = Msg.plain(config.bossName(type), Map.of());
        List<String> lore = List.of(
                "<gray>보스 <white>" + bossPlain + "</white> 처치 시 얻는 전용 강화 재료입니다.</gray>",
                "<gray>무한의 탑 5층 단위 보스 보상으로도 1개씩 얻습니다.</gray>",
                "<dark_gray>PDC 서명이 붙은 RoyMob 전용 재료 (roymc:mob_material)</dark_gray>");
        int safeAmount = Math.max(1, Math.min(64, amount));
        // RoyCore ItemUtil 에 의존하지 않고 순수 Bukkit/Adventure API 로 생성 (RoyCore 미설치 단독 기동 지원).
        ItemStack item = new ItemStack(material, safeAmount);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Msg.parse(name, Map.of())
                    .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
            List<Component> loreComponents = new ArrayList<>();
            for (String line : lore) {
                loreComponents.add(Msg.parse(line, Map.of())
                        .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
            }
            meta.lore(loreComponents);
            try {
                meta.setEnchantmentGlintOverride(true);
            } catch (RuntimeException ignored) {
                // 구버전 호환 무시
            }
            meta.getPersistentDataContainer().set(PDC_MOB_MATERIAL, PersistentDataType.STRING, materialId);
            String model = config.materialModel(materialId);
            if (model != null && !model.isBlank()) {
                NamespacedKey key = NamespacedKey.fromString(model.trim());
                if (key != null) {
                    meta.setItemModel(key);
                }
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean isMaterial(ItemStack item) {
        return materialId(item) != null;
    }

    /** 아이템의 재료 ID (ember_core 등), 아니면 null. */
    public String materialId(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        try {
            ItemMeta meta = item.getItemMeta();
            if (meta == null) {
                return null;
            }
            String id = meta.getPersistentDataContainer().get(PDC_MOB_MATERIAL, PersistentDataType.STRING);
            return id == null || id.isBlank() ? null : id.trim().toLowerCase(java.util.Locale.ROOT);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 아이템의 재료 → 보스 ID (ignis 등), 아니면 null. */
    public String materialBossId(ItemStack item) {
        String materialId = materialId(item);
        if (materialId == null) {
            return null;
        }
        BossType type = config.bossOfMaterialId(materialId);
        return type == null ? null : type.id();
    }

    public String materialIdForBoss(String bossId) {
        BossType type = BossType.byIdOrNull(bossId);
        return type == null ? null : config.bossMaterialId(type);
    }

    public String materialPlainName(String bossId) {
        BossType type = BossType.byIdOrNull(bossId);
        if (type == null) {
            return "";
        }
        String materialId = config.bossMaterialId(type);
        return Msg.plain(config.materialName(materialId), Map.of());
    }

    public RoyMobPlugin plugin() {
        return plugin;
    }

    // ------------------------------------------------------------------
    // 0.2.0 보스 4종 외형 장비 — 전용 왕관/투구 · 염색 가죽 갑옷 · 전용 무기
    // ------------------------------------------------------------------

    /** 보스 전용 왕관/투구 item_model. */
    public static String bossHeadgearModel(BossType type) {
        return switch (type) {
            case IGNIS -> MODEL_BOSS_CROWN_IGNIS;
            case GIGANTOS -> MODEL_BOSS_HELM_GIGANTOS;
            case RAGNAR -> MODEL_BOSS_CROWN_RAGNAR;
            case NIVEA -> MODEL_BOSS_CROWN_NIVEA;
        };
    }

    private static String bossHeadgearName(BossType type) {
        return switch (type) {
            case IGNIS -> "염화의 왕관";
            case GIGANTOS -> "거신의 투구";
            case RAGNAR -> "뇌신의 관";
            case NIVEA -> "설원의 왕관";
        };
    }

    /**
     * 보스 머리 장식(왕관/투구) 1개 — base {@code PAPER} + item_model.
     * ignis·ragnar·nivea 는 머리 슬롯(CustomHeadLayer)에, gigantos 는 ItemDisplay 에 붙여 머리 위에 띄웁니다.
     */
    public ItemStack createBossHeadgear(BossType type) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Msg.parse("<bold>" + bossHeadgearName(type) + "</bold>", Map.of())
                    .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
            try {
                meta.setEnchantmentGlintOverride(false);
            } catch (RuntimeException ignored) {
                // 무시
            }
            applyModel(meta, bossHeadgearModel(type));
            tagEquip(meta, type, "head");
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * 보스 전용 무기 — ignis 불타는 대검({@code NETHERITE_SWORD} + 적염도 t2 모델 + 글로우) ·
     * ragnar 천뢰부({@code NETHERITE_AXE} + 천뢰부 t2 모델 + 글로우) ·
     * nivea 빙월궁({@code BOW} + 빙월궁 t2 모델 + 글로우) · gigantos 는 없음(null).
     */
    public ItemStack createBossWeapon(BossType type) {
        Material material;
        String model;
        String name;
        switch (type) {
            case IGNIS -> {
                material = Material.NETHERITE_SWORD;
                model = MODEL_BOSS_WEAPON_IGNIS;
                name = "불타는 대검";
            }
            case RAGNAR -> {
                material = Material.NETHERITE_AXE;
                model = MODEL_BOSS_WEAPON_RAGNAR;
                name = "뇌전의 도끼";
            }
            case NIVEA -> {
                material = Material.BOW;
                model = MODEL_BOSS_WEAPON_NIVEA;
                name = "서리 활";
            }
            default -> {
                return null; // gigantos: 무기 없음
            }
        }
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Msg.parse("<bold>" + name + "</bold>", Map.of())
                    .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
            try {
                meta.setEnchantmentGlintOverride(true);
            } catch (RuntimeException ignored) {
                // 무시
            }
            applyModel(meta, model);
            stripAttributes(meta); // 무기 공격력 모디파이어가 보스 공격력(14×배율)을 바꾸지 않게
            tagEquip(meta, type, "hand");
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * 보스 염색 가죽 갑옷 3종(상의·바지·부츠) — 슬롯 → 아이템 맵.
     * gigantos({@code IRON_GOLEM})는 갑옷 슬롯 렌더 레이어가 없어 빈 맵을 돌려줍니다.
     */
    public Map<EquipmentSlot, ItemStack> createBossArmor(BossType type) {
        Map<EquipmentSlot, ItemStack> out = new LinkedHashMap<>();
        int[] colors;
        boolean glint;
        switch (type) {
            case IGNIS -> {
                colors = new int[]{0x4A1010, 0x390C0C, 0x2C0808}; // 짙은 적흑색
                glint = false;
            }
            case RAGNAR -> {
                colors = new int[]{0x1D3B60, 0x17304E, 0x122640}; // 짙은 남청·은색
                glint = false;
            }
            case NIVEA -> {
                colors = new int[]{0xD9F0FD, 0xC2E6FA, 0xABDAF4}; // 빙청색·흰색 (글로우)
                glint = true;
            }
            default -> {
                return out; // gigantos: 갑옷 슬롯 미지원
            }
        }
        EquipmentSlot[] slots = { EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
        Material[] materials = { Material.LEATHER_CHESTPLATE, Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS };
        String[] parts = { "상의", "하의", "부츠" };
        String[] tags = { "chest", "legs", "feet" };
        for (int i = 0; i < 3; i++) {
            ItemStack item = new ItemStack(materials[i]);
            ItemMeta raw = item.getItemMeta();
            if (raw instanceof LeatherArmorMeta meta) {
                meta.setColor(Color.fromRGB(colors[i]));
                meta.displayName(Msg.parse("<bold>" + bossHeadgearName(type) + " " + parts[i] + "</bold>", Map.of())
                        .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
                if (glint) {
                    try {
                        meta.setEnchantmentGlintOverride(true);
                    } catch (RuntimeException ignored) {
                        // 무시
                    }
                }
                stripAttributes(meta); // 방어구 방어력 모디파이어가 보스 방어(8)를 바꾸지 않게
                tagEquip(meta, type, tags[i]);
                item.setItemMeta(meta);
                out.put(slots[i], item);
            }
        }
        return out;
    }

    /** 아이템이 로이몹 보스 외형 장비(PDC {@code roymc:mob_equip})인지. */
    public static boolean isBossEquipment(ItemStack item) {
        return bossEquipmentTag(item) != null;
    }

    /** 보스 외형 장비 PDC 값 ("<bossId>:<part>"), 아니면 null. */
    public static String bossEquipmentTag(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        try {
            ItemMeta meta = item.getItemMeta();
            if (meta == null) {
                return null;
            }
            return meta.getPersistentDataContainer().get(PDC_MOB_EQUIP, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 아이템의 item_model ("roymc:...") 문자열, 없으면 null. */
    public static String itemModelOf(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        try {
            ItemMeta meta = item.getItemMeta();
            if (meta == null || !meta.hasItemModel()) {
                return null;
            }
            NamespacedKey key = meta.getItemModel();
            return key == null ? null : key.asString();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static void applyModel(ItemMeta meta, String model) {
        if (model == null || model.isBlank()) {
            return;
        }
        NamespacedKey key = NamespacedKey.fromString(model.trim());
        if (key != null) {
            meta.setItemModel(key);
        }
    }

    /** 장비의 attribute_modifiers 를 비워 보스 스펙(config 수치)을 그대로 유지합니다. */
    private static void stripAttributes(ItemMeta meta) {
        try {
            meta.setAttributeModifiers(ImmutableMultimap.of());
        } catch (RuntimeException ignored) {
            // 무시 — 26.3 미지원 환경 없음
        }
    }

    private void tagEquip(ItemMeta meta, BossType type, String part) {
        meta.getPersistentDataContainer().set(PDC_MOB_EQUIP, PersistentDataType.STRING,
                type.id() + ":" + part.toLowerCase(Locale.ROOT));
    }
}
