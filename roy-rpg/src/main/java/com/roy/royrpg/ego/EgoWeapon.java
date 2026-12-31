package com.roy.royrpg.ego;

import com.roy.royrpg.weapon.WeaponCategory;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * 0.12.0 에고 무기 5종 정의(코드 기본값 + config {@code ego.weapons.<id>.*} 덮어쓰기).
 *
 * <ul>
 *   <li>{@code flame_sword} — [에고] 적염도 · 검 · NETHERITE_SWORD · 사거리 +2.0 · 화염 속성</li>
 *   <li>{@code thunder_axe} — [에고] 천뢰부 · 도끼 · NETHERITE_AXE · 사거리 +1.5 · 감전/체인 라이트닝/낙뢰 강타 (0.12.2: 추가 피해 4.0 · 전용 강화 누적 +20)</li>
 *   <li>{@code frost_bow} — [에고] 빙월궁 · 활 · BOW · 화살 불필요 자체 무한 · 얼음 연발(레이캐스트)/얼음 장판(Shift+좌클릭)</li>
 *   <li>{@code jincheon} — [에고] 진천 · 검 · NETHERITE_SWORD · 사거리 +3.0 · 보조손 봉인/느린 공속(0.88회/초)/파쇄 허용 (0.12.2: 전용 강화 누적 +26)</li>
 *   <li>{@code god_eater} — [에고] 갓이터 · 검 · NETHERITE_SWORD · 사거리 +2.0 · 나약함/둔화 평타/부식의 참격/포식 (0.12.2: +10% · 사거리 +2.0)</li>
 * </ul>
 *
 * <p>모든 무기는 {@code roymc:ego_id}·{@code roymc:ego_level}·{@code roymc:ego_uid}·
 * {@code roymc:owner_uuid} PDC 키를 공유합니다. 기존 0.10.x 적염도의 {@code roymc:ego_type = "sword"}는
 * 그대로 두고, 0.11.0 신규 무기는 {@code "weapon"}을 기록합니다.</p>
 */
public enum EgoWeapon {
    FLAME_SWORD("flame_sword", WeaponCategory.SWORD, "검", Material.NETHERITE_SWORD,
            "<gradient:#f97316:#dc2626><bold>[에고] 적염도</bold></gradient>",
            "fire", "ego_sword_01", "flame_path", "flame_whirlwind", "sword", 2.0, 20,
            "ember_core", "염화의 핵"),
    THUNDER_AXE("thunder_axe", WeaponCategory.AXE_MACE, "도끼", Material.NETHERITE_AXE,
            "<gradient:#38bdf8:#1d4ed8><bold>[에고] 천뢰부</bold></gradient>",
            "thunder", "ego_thunder_axe_01", "chain_lightning", "thunder_strike", "weapon", 4.0, 20,
            "storm_essence", "뇌신의 정수"),
    FROST_BOW("frost_bow", WeaponCategory.BOW_CROSSBOW, "활", Material.BOW,
            "<gradient:#bae6fd:#3b82f6><bold>[에고] 빙월궁</bold></gradient>",
            "frost", "ego_frost_bow_01", "frost_burst", "frost_field", "weapon", 0.0, 20,
            "frost_crystal", "빙결의 결정"),
    JINCHEON("jincheon", WeaponCategory.SWORD, "검", Material.NETHERITE_SWORD,
            "<gradient:#fde68a:#a8a29e><bold>[에고] 진천</bold></gradient>",
            "steel", "ego_jincheon_01", "shockwave", "cheonbung", "weapon", 4.0, 20,
            "colossus_heart", "거신의 심장"),
    // 0.14.1: 갓이터는 전용 보스가 없으므로 boss-material-id 빈 값 → 4~5강도 각성석으로 안전 폴백
    GOD_EATER("god_eater", WeaponCategory.SWORD, "검", Material.NETHERITE_SWORD,
            "<gradient:#7c3aed:#111827><bold>[에고] 갓이터</bold></gradient>",
            "dark", "ego_god_eater_01", "corrosive_slash", "devour", "weapon", 1.0, 20,
            "", "");

    /** 0.11.0: 신규 무기 3종이 쓰는 PDC ego_type 값 (기존 적염도는 "sword" 유지). */
    public static final String TYPE_WEAPON = "weapon";
    public static final String TYPE_SWORD = "sword";

    private final String id;
    private final WeaponCategory category;
    private final String categoryLabel;
    private final Material defaultMaterial;
    private final String defaultName;
    private final String auraStyle;
    private final String defaultModelBase;
    private final String skillFirst;
    private final String skillSecond;
    private final String egoType;
    private final double defaultAttackBonus;
    private final int defaultRequiredLevel;
    private final String defaultBossMaterialId;
    private final String defaultBossMaterialName;

    EgoWeapon(String id, WeaponCategory category, String categoryLabel, Material defaultMaterial,
              String defaultName, String auraStyle, String defaultModelBase,
              String skillFirst, String skillSecond, String egoType,
              double defaultAttackBonus, int defaultRequiredLevel,
              String defaultBossMaterialId, String defaultBossMaterialName) {
        this.id = id;
        this.category = category;
        this.categoryLabel = categoryLabel;
        this.defaultMaterial = defaultMaterial;
        this.defaultName = defaultName;
        this.auraStyle = auraStyle;
        this.defaultModelBase = defaultModelBase;
        this.skillFirst = skillFirst;
        this.skillSecond = skillSecond;
        this.egoType = egoType;
        this.defaultAttackBonus = defaultAttackBonus;
        this.defaultRequiredLevel = defaultRequiredLevel;
        this.defaultBossMaterialId = defaultBossMaterialId == null ? "" : defaultBossMaterialId;
        this.defaultBossMaterialName = defaultBossMaterialName == null ? "" : defaultBossMaterialName;
    }

    /** 0.14.1: 4~5강 전용 보스 재료 ID 기본값 (RoyMob materials.<id> · 갓이터는 빈 값 → 각성석 폴백). */
    public String defaultBossMaterialId() {
        return defaultBossMaterialId;
    }

    /** 0.14.1: RoyMob 미설치 시 안내용 보스 재료 평문 이름 기본값 (염화의 핵 등 · 갓이터는 빈 값). */
    public String defaultBossMaterialName() {
        return defaultBossMaterialName;
    }

    public boolean hasDefaultBossMaterial() {
        return !defaultBossMaterialId.isBlank();
    }

    public String id() {
        return id;
    }

    public WeaponCategory category() {
        return category;
    }

    /** 안내 문구에 쓰는 숙련도 이름 (검/도끼/활). */
    public String categoryLabel() {
        return categoryLabel;
    }

    public Material defaultMaterial() {
        return defaultMaterial;
    }

    public String defaultName() {
        return defaultName;
    }

    /** 오라 스타일: fire | thunder | frost | steel. */
    public String auraStyle() {
        return auraStyle;
    }

    /** item_model 기본 베이스 (tier0 · tier1 = base_t1 · tier2 = base_t2). */
    public String defaultModelBase() {
        return defaultModelBase;
    }

    public String defaultTier0Model() {
        return "roymc:" + defaultModelBase;
    }

    public String defaultTier1Model() {
        return "roymc:" + defaultModelBase + "_t1";
    }

    public String defaultTier2Model() {
        return "roymc:" + defaultModelBase + "_t2";
    }

    /** 좌클릭(1번) 스킬 키. */
    public String skillFirst() {
        return skillFirst;
    }

    /** 우클릭(2번) 스킬 키. 빙월궁은 Shift+좌클릭. */
    public String skillSecond() {
        return skillSecond;
    }

    /** PDC ego_type 값 — 적염도는 기존 호환을 위해 "sword", 신규 3종은 "weapon". */
    public String egoType() {
        return egoType;
    }

    public double defaultAttackBonus() {
        return defaultAttackBonus;
    }

    public int defaultRequiredLevel() {
        return defaultRequiredLevel;
    }

    /** 타격 사거리 보너스 기본값(블록) — 적염도 2.0 · 천뢰부 1.5 · 빙월궁 0.0 · 진천 3.0 · 갓이터 2.0(0.12.2). */
    public double defaultReachBonus() {
        return switch (this) {
            case FLAME_SWORD -> 2.0;
            case THUNDER_AXE -> 1.5;
            case FROST_BOW -> 0.0;
            case JINCHEON -> 3.0;
            case GOD_EATER -> 2.0;
        };
    }

    /**
     * 0.12.2 전용 강화 단계별 공격력 증가분 기본값 (0→1, 1→2, 2→3, 3→4, 4→5).
     * 진천 +2/+3/+5/+7/+9(누적 +26) · 천뢰부 +1/+2/+4/+5/+8(누적 +20) · 나머지 3종 +1/+2/+3/+4/+6(누적 +16).
     */
    public int[] defaultEnhanceStepBonuses() {
        return switch (this) {
            case JINCHEON -> new int[]{2, 3, 5, 7, 9};
            case THUNDER_AXE -> new int[]{1, 2, 4, 5, 8};
            default -> new int[]{1, 2, 3, 4, 6};
        };
    }

    /** 0.12.2: 갓이터 나약함 대상 추가 피해 배율 기본값 (+10%). */
    public double defaultWeaknessBonusMultiplier() {
        return this == GOD_EATER ? 1.10 : 1.0;
    }

    public boolean isBow() {
        return this == FROST_BOW;
    }

    public boolean isFlameSword() {
        return this == FLAME_SWORD;
    }

    public boolean isJincheon() {
        return this == JINCHEON;
    }

    public boolean isGodEater() {
        return this == GOD_EATER;
    }

    /** 스킬 키가 이 무기의 스킬인지. */
    public boolean ownsSkill(String skillKey) {
        return skillKey != null && (skillKey.equals(skillFirst) || skillKey.equals(skillSecond));
    }

    public static EgoWeapon byIdOrNull(String egoId) {
        if (egoId == null || egoId.isBlank()) {
            return null;
        }
        String lower = egoId.trim().toLowerCase(Locale.ROOT);
        for (EgoWeapon weapon : values()) {
            if (weapon.id.equals(lower)) {
                return weapon;
            }
        }
        return null;
    }

    public static EgoWeapon byId(String egoId) {
        EgoWeapon weapon = byIdOrNull(egoId);
        return weapon == null ? FLAME_SWORD : weapon;
    }

    /**
     * 명령어·탭 완성용 별칭 → 에고 ID.
     * sword/flame_sword/적염도 · axe/thunder_axe/천뢰부 · bow/frost_bow/빙월궁 · greatsword/jincheon/진천 · god_eater/godeater/갓이터
     */
    public static String resolveAlias(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "sword", "에고검", "flame_sword", "flame", "적염도" -> FLAME_SWORD.id;
            case "axe", "thunder_axe", "thunder", "천뢰부" -> THUNDER_AXE.id;
            case "bow", "frost_bow", "frost", "빙월궁" -> FROST_BOW.id;
            case "greatsword", "jincheon", "진천" -> JINCHEON.id;
            case "god_eater", "godeater", "갓이터" -> GOD_EATER.id;
            default -> null;
        };
    }

    /** 정적 PDC 읽기 — ItemStack 이 진천(ego_id=jincheon)인지 (특수 인챈트 파쇄 허용 판정용). */
    public static boolean isJincheonItem(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        try {
            var meta = item.getItemMeta();
            if (meta == null) {
                return false;
            }
            String id = meta.getPersistentDataContainer().get(EgoItemFactory.PDC_EGO_ID, PersistentDataType.STRING);
            return JINCHEON.id.equals(id);
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
