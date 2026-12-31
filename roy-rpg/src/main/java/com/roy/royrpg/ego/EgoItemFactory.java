package com.roy.royrpg.ego;

import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * 0.10.0 → 0.12.0 에고 무기 5종([에고] 적염도 · 천뢰부 · 빙월궁 · 진천 · 갓이터)·에고 아이템 3종 생성/판별 팩토리.
 *
 * <p>모든 PDC 키는 {@code roymc:} 네임스페이스입니다.</p>
 * <ul>
 *   <li>{@code roymc:ego_id} — 에고 ID ({@code flame_sword} / {@code thunder_axe} / {@code frost_bow} / {@code jincheon} / {@code god_eater})</li>
 *   <li>{@code roymc:ego_type} — 기존 적염도 {@code "sword"} (호환 유지) · 0.11.0 신규 3종 {@code "weapon"}</li>
 *   <li>{@code roymc:ego_level} — 강화 단계 (0~5, INTEGER)</li>
 *   <li>{@code roymc:ego_uid} — 아이템 고유 UUID (STRING)</li>
 *   <li>{@code roymc:owner_uuid} — 귀속된 플레이어 UUID (STRING, 미귀속이면 빈 문자열)</li>
 *   <li>{@code roymc:ego_item_type} — {@code "material"} / {@code "fragment"} / {@code "stone"}</li>
 * </ul>
 *
 * <p>item_model 3단계: 0~2강 {@code _01} · 3~4강 {@code _01_t1} · 5강 {@code _01_t2}
 * (무기별 베이스는 {@link EgoWeapon} 참고). 리소스팩을 적용하지 않아도 바닐라 무기로 정상 동작합니다.</p>
 *
 * <p>타격 사거리: {@code ego.weapons.<id>.reach-bonus} → Paper 26.3
 * {@link Attribute#ENTITY_INTERACTION_RANGE} {@link AttributeModifier}
 * ({@link EquipmentSlotGroup#MAINHAND} · {@link AttributeModifier.Operation#ADD_NUMBER}).</p>
 */
public final class EgoItemFactory {
    public static final String NS = "roymc";

    public static final NamespacedKey PDC_EGO_ID = new NamespacedKey(NS, "ego_id");
    public static final NamespacedKey PDC_EGO_TYPE = new NamespacedKey(NS, "ego_type");
    public static final NamespacedKey PDC_EGO_LEVEL = new NamespacedKey(NS, "ego_level");
    public static final NamespacedKey PDC_EGO_UID = new NamespacedKey(NS, "ego_uid");
    public static final NamespacedKey PDC_OWNER_UUID = new NamespacedKey(NS, "owner_uuid");
    public static final NamespacedKey PDC_EGO_ITEM_TYPE = new NamespacedKey(NS, "ego_item_type");
    public static final NamespacedKey PDC_EGO_NPC = new NamespacedKey(NS, "ego_npc");
    /** 0.11.0: 빙월궁 화살 불필요용 임시 화살 태그 (값 = 주입한 플레이어 UUID). */
    public static final NamespacedKey PDC_EGO_TEMP_ARROW = new NamespacedKey(NS, "ego_temp_arrow");
    /** 0.11.0: 빙월궁/빙월궁 스킬 화살 표식 (값 = 해제 스킬키 또는 "normal"). */
    public static final NamespacedKey PDC_EGO_FROST_ARROW = new NamespacedKey(NS, "ego_frost_arrow");
    /** 0.11.0: 진천 전용 필드 화살 표식. */
    public static final NamespacedKey PDC_EGO_FROST_FIELD_ARROW = new NamespacedKey(NS, "ego_frost_field_arrow");
    /** 0.12.0: 갓이터 포식 게이지 누적 회복량 (DOUBLE, 0.0~max-stored-heal). 아이템 PDC에 저장 — 무기 스왑·재접속에도 해당 무기만 따라갑니다. */
    public static final NamespacedKey PDC_EGO_DEVOUR = new NamespacedKey(NS, "ego_devour_stored");

    /** 타격 사거리 AttributeModifier 키 (roymc:ego_reach_bonus). */
    public static final NamespacedKey MODIFIER_REACH = new NamespacedKey(NS, "ego_reach_bonus");
    /** 0.11.0: 진천 공격력 AttributeModifier 키 (roymc:ego_jincheon_damage). */
    public static final NamespacedKey MODIFIER_JINCHEON_DAMAGE = new NamespacedKey(NS, "ego_jincheon_damage");
    /** 0.11.0: 진천 느린 공속 AttributeModifier 키 (roymc:ego_jincheon_speed). */
    public static final NamespacedKey MODIFIER_JINCHEON_SPEED = new NamespacedKey(NS, "ego_jincheon_speed");

    public static final String TYPE_SWORD = EgoWeapon.TYPE_SWORD;
    public static final String TYPE_WEAPON = EgoWeapon.TYPE_WEAPON;
    public static final String ITEM_MATERIAL = "material";
    public static final String ITEM_FRAGMENT = "fragment";
    public static final String ITEM_STONE = "stone";
    /** 0.14.0: 에고 무기 선택 교환권 — 활성 에고 무기 5종 중 1자루를 골라 교환 (10층 최초 1회 클리어 보상). */
    public static final String ITEM_SELECT_TICKET = "select_ticket";

    private static final String SEPARATOR = "<dark_gray>──────────────────</dark_gray>";

    private final RoyRPGPlugin plugin;

    public EgoItemFactory(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    private RpgConfig cfg() {
        return plugin.rpgConfig();
    }

    // ------------------------------------------------------------------
    // 에고 무기 (4종 공용)
    // ------------------------------------------------------------------

    /** 에고 무기 1자루 (새 ego_uid · 지정 단계 · 지정 귀속 상태). */
    public ItemStack createSword(String egoId, int level, String ownerUuid) {
        return createWeapon(egoId, level, ownerUuid, UUID.randomUUID());
    }

    /** 에고 무기 1자루 (ego_uid 지정). */
    public ItemStack createSword(String egoId, int level, String ownerUuid, UUID egoUid) {
        return createWeapon(egoId, level, ownerUuid, egoUid);
    }

    /** 0.11.0: 에고 무기 1자루 생성 (egoId = flame_sword | thunder_axe | frost_bow | jincheon). */
    public ItemStack createWeapon(String egoId, int level, String ownerUuid) {
        return createWeapon(egoId, level, ownerUuid, UUID.randomUUID());
    }

    /** 0.11.0: 에고 무기 1자루 생성 (ego_uid 지정). */
    public ItemStack createWeapon(String egoId, int level, String ownerUuid, UUID egoUid) {
        EgoWeapon def = EgoWeapon.byId(egoId);
        String id = def.id();
        int safeLevel = clampLevel(id, level);
        String owner = ownerUuid == null ? "" : ownerUuid;
        UUID uid = egoUid == null ? UUID.randomUUID() : egoUid;

        Material material = cfg().egoSwordMaterial(id);
        String displayName = swordDisplayName(id, safeLevel);
        List<String> lore = buildLore(id, safeLevel, owner);
        boolean glow = safeLevel >= 3;
        ItemStack item = ItemUtil.create(material, 1, displayName, lore, glow, -1, false, Map.of());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(PDC_EGO_ID, PersistentDataType.STRING, id);
        pdc.set(PDC_EGO_TYPE, PersistentDataType.STRING, def.egoType());
        pdc.set(PDC_EGO_LEVEL, PersistentDataType.INTEGER, safeLevel);
        pdc.set(PDC_EGO_UID, PersistentDataType.STRING, uid.toString());
        pdc.set(PDC_OWNER_UUID, PersistentDataType.STRING, owner);
        // 0.10.3: 에고 무기 내구도 무한(setUnbreakable) + 강화 단계별 glint(0~2강 OFF · 3강 이상 ON)
        applyUnbreakable(meta);
        applyAuraGlint(meta, safeLevel);
        applyItemModel(meta, cfg().egoItemModel(id, cfg().egoModelTier(safeLevel)));
        applyReachModifier(meta, id);
        applyWeaponAttributes(meta, id);
        item.setItemMeta(meta);
        return item;
    }

    /** 내구도 무한: unbreakable=true, Damageable 피해 0으로 초기화. */
    private static void applyUnbreakable(ItemMeta meta) {
        meta.setUnbreakable(true);
        if (meta instanceof Damageable damageable && damageable.getDamage() != 0) {
            damageable.setDamage(0);
        }
    }

    /** 강화 단계별 오라 glint: 0~2강 OFF(반짝임 없음) · 3강 이상 ON. */
    private static void applyAuraGlint(ItemMeta meta, int level) {
        meta.setEnchantmentGlintOverride(level >= 3 ? Boolean.TRUE : Boolean.FALSE);
    }

    /**
     * 0.10.3: 이미 만들어진 에고 무기(구버전 포함)의 내구도 무한·피해 0·단계별 glint를 제자리에서 보정합니다.
     * 강화·귀속·평타(allowUse) 시 호출되며, 바뀐 내용이 있으면 true를 반환합니다.
     */
    public boolean ensureSwordState(ItemStack sword) {
        return ensureWeaponState(sword);
    }

    /** 0.11.0: 에고 무기 상태 보정 (내구도 무한·피해 0·glint). */
    public boolean ensureWeaponState(ItemStack weapon) {
        if (!isEgoWeapon(weapon)) {
            return false;
        }
        ItemMeta meta = weapon.getItemMeta();
        if (meta == null) {
            return false;
        }
        int level = level(weapon);
        Boolean wantGlint = level >= 3 ? Boolean.TRUE : Boolean.FALSE;
        boolean changed = false;
        if (!meta.isUnbreakable()) {
            meta.setUnbreakable(true);
            changed = true;
        }
        if (meta instanceof Damageable damageable && damageable.getDamage() != 0) {
            damageable.setDamage(0);
            changed = true;
        }
        Boolean currentGlint = meta.hasEnchantmentGlintOverride() ? meta.getEnchantmentGlintOverride() : null;
        if (!wantGlint.equals(currentGlint)) {
            meta.setEnchantmentGlintOverride(wantGlint);
            changed = true;
        }
        if (changed) {
            weapon.setItemMeta(meta);
        }
        return changed;
    }

    /** 기존 에고 무기 ItemStack의 표시·item_model·PDC를 현재 PDC 값 기준으로 다시 만듭니다(제자리 갱신). */
    public ItemStack refreshSword(ItemStack sword) {
        return refreshWeapon(sword);
    }

    /** 0.11.0: 기존 에고 무기 ItemStack을 PDC 값 기준으로 다시 만듭니다. */
    public ItemStack refreshWeapon(ItemStack weapon) {
        if (!isEgoWeapon(weapon)) {
            return weapon;
        }
        String egoId = egoId(weapon);
        int level = level(weapon);
        String owner = ownerUuidRaw(weapon);
        UUID uid = egoUuid(weapon);
        // 0.12.0: 갓이터 포식 게이지 — 강화·귀속·표시 갱신으로 메타를 다시 만들어도 누적량을 잃지 않게 보존합니다.
        double devour = devourStored(weapon);
        ItemStack fresh = createWeapon(egoId, level, owner, uid == null ? UUID.randomUUID() : uid);
        if (devour > 0.0 && fresh.getItemMeta() != null) {
            ItemMeta freshMeta = fresh.getItemMeta();
            freshMeta.getPersistentDataContainer().set(PDC_EGO_DEVOUR, PersistentDataType.DOUBLE, devour);
            fresh.setItemMeta(freshMeta);
        }
        weapon.setType(fresh.getType());
        weapon.setItemMeta(fresh.getItemMeta());
        return weapon;
    }

    // ------------------------------------------------------------------
    // 0.12.0 갓이터 — 포식 게이지 (아이템 PDC DOUBLE)
    // ------------------------------------------------------------------

    /** 포식 게이지에 저장된 회복량(HP). 없으면 0.0. */
    public double devourStored(ItemStack weapon) {
        if (weapon == null || weapon.getType().isAir()) {
            return 0.0;
        }
        ItemMeta meta = weapon.getItemMeta();
        if (meta == null) {
            return 0.0;
        }
        try {
            Double value = meta.getPersistentDataContainer().get(PDC_EGO_DEVOUR, PersistentDataType.DOUBLE);
            if (value == null || value.isNaN() || value <= 0.0) {
                return 0.0;
            }
            return value;
        } catch (RuntimeException ex) {
            return 0.0;
        }
    }

    /** 포식 게이지를 값으로 덮어씁니다(0 이하는 키 제거). 아이템 메타를 제자리에서 갱신합니다. */
    public void setDevourStored(ItemStack weapon, double value) {
        if (weapon == null || weapon.getType().isAir()) {
            return;
        }
        ItemMeta meta = weapon.getItemMeta();
        if (meta == null) {
            return;
        }
        if (value <= 0.0 || Double.isNaN(value)) {
            meta.getPersistentDataContainer().remove(PDC_EGO_DEVOUR);
        } else {
            meta.getPersistentDataContainer().set(PDC_EGO_DEVOUR, PersistentDataType.DOUBLE, value);
        }
        weapon.setItemMeta(meta);
    }

    /**
     * 0.12.0: 포식 게이지에 회복량을 더합니다(상한 {@code max-stored-heal}에서 멈춤).
     *
     * @return 추가 후 저장된 게이지
     */
    public double addDevourStored(ItemStack weapon, double amount) {
        if (weapon == null || weapon.getType().isAir() || amount <= 0.0 || Double.isNaN(amount)) {
            return devourStored(weapon);
        }
        String egoId = egoId(weapon);
        double max = cfg().egoSkillDouble(egoId == null ? EgoWeapon.GOD_EATER.id() : egoId,
                RpgConfig.EGO_SKILL_DEVOUR, "max-stored-heal", 20.0);
        if (max <= 0.0) {
            max = 20.0;
        }
        double current = devourStored(weapon);
        double next = Math.min(max, current + amount);
        if (next > current) {
            setDevourStored(weapon, next);
        }
        return next;
    }

    /** 강화 단계를 바꾸고 표시를 갱신합니다. */
    public ItemStack setLevel(ItemStack weapon, int level) {
        if (!isEgoWeapon(weapon)) {
            return weapon;
        }
        String id = egoId(weapon);
        int safeLevel = clampLevel(id, level);
        ItemMeta meta = weapon.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(PDC_EGO_LEVEL, PersistentDataType.INTEGER, safeLevel);
            weapon.setItemMeta(meta);
        }
        return refreshWeapon(weapon);
    }

    /** 귀속 플레이어를 기록하고 표시를 갱신합니다. */
    public ItemStack bindOwner(ItemStack weapon, UUID owner) {
        if (!isEgoWeapon(weapon) || owner == null) {
            return weapon;
        }
        ItemMeta meta = weapon.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(PDC_OWNER_UUID, PersistentDataType.STRING, owner.toString());
            weapon.setItemMeta(meta);
        }
        return refreshWeapon(weapon);
    }

    private int clampLevel(String egoId, int level) {
        int max = cfg().egoMaxLevel(egoId);
        return Math.max(0, Math.min(max, level));
    }

    /** 이름 + (1강 이상) {@code +N} 접미사. */
    public String swordDisplayName(String egoId, int level) {
        String base = cfg().egoSwordName(EgoWeapon.byId(egoId).id());
        return level > 0 ? base + " <gold>+" + level + "</gold>" : base;
    }

    /** 메시지용 평문 이름 (MiniMessage 색상 제거 · 단계 접미사 없음). */
    public String swordPlainName(String egoId) {
        return Msg.plain(Msg.parse(cfg().egoSwordName(EgoWeapon.byId(egoId).id()), Map.of()));
    }

    private List<String> buildLore(String egoId, int level, String ownerUuid) {
        RpgConfig c = cfg();
        EgoWeapon def = EgoWeapon.byId(egoId);
        String id = def.id();
        int max = c.egoMaxLevel(id);
        int attackBonus = c.egoAttackBonusAt(id, level);
        int cooldownPercent = (int) Math.round((1.0 - c.egoCooldownMultiplier(id, level)) * 100.0);
        double reach = c.egoReachBonus(id);
        int required = c.egoRequiredLevel(id);

        String ownerLine = ownerUuid == null || ownerUuid.isBlank()
                ? "<gray>귀속: <white>미귀속</white></gray> <dark_gray>(처음 사용하는 플레이어에게 귀속됩니다)</dark_gray>"
                : "<gray>귀속: <aqua>" + ownerDisplayName(ownerUuid) + "</aqua></gray>";

        List<String> lore = new ArrayList<>();
        lore.add("<gold>등급: <bold>에고</bold></gold>");
        lore.add("<dark_gray>에고 무기 · " + elementLabel(def) + "</dark_gray>");
        lore.add("<gray>강화 단계: <gold>" + level + " / " + max + "</gold></gray>");
        lore.add(ownerLine);
        lore.add("<gray>추가 공격력: <red>+" + attackBonus + "</red> <dark_gray>(강화 누적)</dark_gray></gray>");
        lore.add("<gray>쿨타임 감소: <aqua>-" + cooldownPercent + "%</aqua></gray>");
        if (reach > 0.0) {
            lore.add("<gray>사거리: <yellow>+" + trimNumber(reach) + "블록</yellow></gray>");
        }
        lore.add(SEPARATOR);
        switch (def) {
            case FLAME_SWORD -> appendFlameLore(lore, id, c);
            case THUNDER_AXE -> appendThunderLore(lore, id, c);
            case FROST_BOW -> appendFrostLore(lore, id, c);
            case JINCHEON -> appendJincheonLore(lore, id, c);
            case GOD_EATER -> appendGodEaterLore(lore, id, c);
        }
        lore.add("<gray>착용 조건: " + def.categoryLabel() + " 숙련도 <yellow>Lv." + required + "</yellow> 이상</gray>");
        if (EgoEnhanceRequirement.isLegacyMode(c)) {
            lore.add("<gray>강화: 강화 모루에서 각성석 " + c.egoEnhanceStoneCost(id) + "개로 시도 (최대 " + max + "강)</gray>");
        } else {
            int stoneCost = c.egoEnhanceStoneCost(id);
            String bossMat = EgoEnhanceRequirement.bossMaterialDisplayName(c, id);
            if (bossMat.isBlank()) {
                lore.add("<gray>강화: 강화 모루에서 각성석 " + stoneCost + "개로 시도 (1~" + max + "강)</gray>");
            } else {
                lore.add("<gray>강화: 1~3강 각성석 " + stoneCost + "개 · 4~5강 <yellow>" + bossMat + "</yellow> " + stoneCost + "개 (최대 " + max + "강)</gray>");
            }
        }
        return lore;
    }

    private static String elementLabel(EgoWeapon def) {
        return switch (def) {
            case FLAME_SWORD -> "화염";
            case THUNDER_AXE -> "번개";
            case FROST_BOW -> "냉기";
            case JINCHEON -> "강철";
            case GOD_EATER -> "어둠";
        };
    }

    private void appendFlameLore(List<String> lore, String egoId, RpgConfig c) {
        int pathLen = (int) Math.round(c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "length", 5.0));
        double pathSec = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "duration-seconds", 3.0);
        double whirlRadius = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "radius", 3.5);
        double whirlSec = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "duration-seconds", 2.5);
        int rotations = c.egoSkillInt(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "rotations", 3);
        lore.add("<gold>[좌클릭] " + skillDisplayName(RpgConfig.EGO_SKILL_FLAME_PATH) + "</gold> <gray>— 전방 "
                + pathLen + "블록 불길 장판 " + trimNumber(pathSec) + "초</gray>");
        lore.add("<gold>[우클릭] " + skillDisplayName(RpgConfig.EGO_SKILL_FLAME_WHIRLWIND) + "</gold> <gray>— 반경 "
                + trimNumber(whirlRadius) + "블록 " + rotations + "바퀴 · " + trimNumber(whirlSec) + "초 (Shift 취소)</gray>");
        lore.add("<gray>일반 공격: 화염 속성 (발화 + 추가 피해)</gray>");
    }

    private void appendThunderLore(List<String> lore, String egoId, RpgConfig c) {
        int maxTargets = c.egoSkillInt(egoId, RpgConfig.EGO_SKILL_CHAIN_LIGHTNING, "max-targets", 4);
        double chainDamage = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CHAIN_LIGHTNING, "damage", 5.0);
        int stepTicks = c.egoSkillInt(egoId, RpgConfig.EGO_SKILL_CHAIN_LIGHTNING, "step-ticks", 2);
        double radius = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_THUNDER_STRIKE, "radius", 3.0);
        double strikeDamage = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_THUNDER_STRIKE, "damage", 8.0);
        int shockTicks = c.egoSkillInt(egoId, RpgConfig.EGO_SKILL_THUNDER_STRIKE, "slow-ticks", 20);
        double bonusDamage = c.egoAttackBonusDamage(egoId);
        lore.add("<gold>[좌클릭] " + skillDisplayName(RpgConfig.EGO_SKILL_CHAIN_LIGHTNING) + "</gold> <gray>— 최대 "
                + maxTargets + "명 연쇄 · " + trimNumber(stepTicks * 0.05) + "초 간격 · 피해 " + trimNumber(chainDamage) + "</gray>");
        lore.add("<gold>[우클릭] " + skillDisplayName(RpgConfig.EGO_SKILL_THUNDER_STRIKE) + "</gold> <gray>— 바라보는 곳에 벼락 (반경 "
                + trimNumber(radius) + " · 피해 " + trimNumber(strikeDamage) + " · 둔화 " + trimNumber(shockTicks * 0.05) + "초)</gray>");
        lore.add("<gray>일반 공격: 짧은 감전 (둔화 " + trimNumber(c.egoWeaponInt(egoId, "attack.shock-ticks", 12) * 0.05)
                + "초) · 추가 피해 +" + trimNumber(bonusDamage) + "</gray>");
    }

    private void appendFrostLore(List<String> lore, String egoId, RpgConfig c) {
        int volley = c.egoSkillInt(egoId, RpgConfig.EGO_SKILL_FROST_BURST, "shots", 3);
        int interval = c.egoSkillInt(egoId, RpgConfig.EGO_SKILL_FROST_BURST, "interval-ticks", 2);
        double burstDamage = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FROST_BURST, "damage", 6.0);
        double fieldSec = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FROST_FIELD, "duration-seconds", 3.5);
        double fieldRadius = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FROST_FIELD, "radius", 3.0);
        lore.add("<gold>[좌클릭] " + skillDisplayName(RpgConfig.EGO_SKILL_FROST_BURST) + "</gold> <gray>— 조준선 냉기 광선 "
                + volley + "연발 (" + trimNumber(interval * 0.05) + "초 간격 · 피해 " + trimNumber(burstDamage) + " × " + volley + " · 둔화)</gray>");
        lore.add("<gold>[Shift+좌클릭] " + skillDisplayName(RpgConfig.EGO_SKILL_FROST_FIELD) + "</gold> <gray>— 명중 지점에 "
                + trimNumber(fieldSec) + "초 서리 장판 (반경 " + trimNumber(fieldRadius) + " · 대폭 둔화)</gray>");
        lore.add("<gray>일반 공격: 우클릭 시위 당기기(화살 불필요) · 얼음 화살 (서리 + 둔화)</gray>");
    }

    private void appendJincheonLore(List<String> lore, String egoId, RpgConfig c) {
        double radius = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_SHOCKWAVE, "radius", 4.0);
        double damage = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_SHOCKWAVE, "damage", 6.0);
        double duration = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CHEONBUNG, "duration-seconds", 3.0);
        double fieldRadius = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CHEONBUNG, "radius", 4.5);
        lore.add("<gold>[좌클릭] " + skillDisplayName(RpgConfig.EGO_SKILL_SHOCKWAVE) + "</gold> <gray>— 주변 "
                + trimNumber(radius) + "블록 적 전체 넉백 + 피해 " + trimNumber(damage) + "</gray>");
        lore.add("<gold>[우클릭] " + skillDisplayName(RpgConfig.EGO_SKILL_CHEONBUNG) + "</gold> <gray>— 주변 "
                + trimNumber(fieldRadius) + "블록 " + trimNumber(duration) + "초 도트뎀 + 중심 끌어당김</gray>");
        lore.add("<gray>일반 공격: 느린 공속 · 강한 한 방 · 방어 일부 무시 · 휩쓸기</gray>");
        lore.add("<gray>보조손 봉인: 진천을 든 동안 방패·토템 사용 불가</gray>");
        lore.add("<gray>전용 인챈트: <light_purple>파쇄(SHATTER)</light_purple> 허용</gray>");
    }

    /** 0.12.0 갓이터 — 나약함/둔화 평타 · 부식의 참격 · 포식. */
    private void appendGodEaterLore(List<String> lore, String egoId, RpgConfig c) {
        int range = (int) Math.round(c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CORROSIVE_SLASH, "range", 5.0));
        double slashDamage = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_CORROSIVE_SLASH, "damage", 4.0);
        double witherSec = c.egoSkillInt(egoId, RpgConfig.EGO_SKILL_CORROSIVE_SLASH, "wither-ticks", 90) * 0.05;
        double ratioPct = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_DEVOUR, "lifesteal-ratio", 0.15) * 100.0;
        double maxStored = c.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_DEVOUR, "max-stored-heal", 20.0);
        double weakSec = c.egoWeaponInt(egoId, "attack.weakness-ticks", 50) * 0.05;
        double slowSec = c.egoWeaponInt(egoId, "attack.slowness-ticks", 50) * 0.05;
        double bonusPct = (Math.max(1.0, c.egoWeaponDouble(egoId, "attack.weakness-bonus-multiplier", 1.10)) - 1.0) * 100.0;
        lore.add("<gold>[좌클릭] " + skillDisplayName(RpgConfig.EGO_SKILL_CORROSIVE_SLASH) + "</gold> <gray>— 전방 "
                + range + "블록 부채꼴 · 시듬 " + trimNumber(witherSec) + "초 · 피해 " + trimNumber(slashDamage) + "</gray>");
        lore.add("<gold>[우클릭] " + skillDisplayName(RpgConfig.EGO_SKILL_DEVOUR) + "</gold> <gray>— 입힌 피해의 "
                + trimNumber(ratioPct) + "% 누적 · 최대 " + trimNumber(maxStored) + " HP 회복 후 초기화</gray>");
        lore.add("<gray>일반 공격: 나약함 + 둔화 " + trimNumber(weakSec) + "초 (둔화 " + trimNumber(slowSec)
                + "초) · 나약함 대상 +" + trimNumber(bonusPct) + "% 추가 피해</gray>");
    }

    /** 스킬 표시 이름 (config {@code messages.ego-skill-<skill-key>}). */
    public String skillDisplayName(String skillKey) {
        String key = skillKey == null ? "" : skillKey.trim().toLowerCase(java.util.Locale.ROOT);
        String messageKey = "ego-skill-" + key.replace('_', '-');
        return Msg.plain(Msg.raw(plugin, messageKey, Map.of()));
    }

    /** 귀속 표시 이름 (오프라인 캐시 이름 → 없으면 짧은 UUID). */
    public static String ownerDisplayName(String ownerUuid) {
        if (ownerUuid == null || ownerUuid.isBlank()) {
            return "";
        }
        try {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(UUID.fromString(ownerUuid));
            if (offline != null && offline.getName() != null && !offline.getName().isBlank()) {
                return offline.getName();
            }
        } catch (IllegalArgumentException ignored) {
            // 잘못된 UUID 문자열
        }
        return ownerUuid.substring(0, Math.min(8, ownerUuid.length())) + "…";
    }

    private void applyItemModel(ItemMeta meta, String modelKey) {
        if (modelKey == null || modelKey.isBlank()) {
            return;
        }
        NamespacedKey key = NamespacedKey.fromString(modelKey.trim());
        if (key != null) {
            meta.setItemModel(key);
        }
    }

    /** 타격 사거리 AttributeModifier (ENTITY_INTERACTION_RANGE · MAINHAND · ADD_NUMBER). reach <= 0이면 제거만 합니다. */
    private void applyReachModifier(ItemMeta meta, String egoId) {
        try {
            meta.removeAttributeModifier(Attribute.ENTITY_INTERACTION_RANGE);
        } catch (RuntimeException ignored) {
            // 제거할 모디파이어가 없으면 무시
        }
        double reach = cfg().egoReachBonus(egoId);
        if (reach <= 0.0) {
            return;
        }
        AttributeModifier modifier = new AttributeModifier(
                MODIFIER_REACH,
                reach,
                AttributeModifier.Operation.ADD_NUMBER,
                EquipmentSlotGroup.MAINHAND);
        meta.addAttributeModifier(Attribute.ENTITY_INTERACTION_RANGE, modifier);
    }

    /**
     * 0.11.0 진천 전용 장비 속성: 느린 공속(-3.12 → 초당 0.88회 · 0.12.2) + 높은 기본 공격력(+11 → 기본 12).
     * 다른 에고 무기는 기본 바닐라(재료) 속성을 그대로 씁니다.
     */
    private void applyWeaponAttributes(ItemMeta meta, String egoId) {
        EgoWeapon def = EgoWeapon.byId(egoId);
        if (!def.isJincheon()) {
            return;
        }
        // 재료(네더라이트 검) 기본 모디파이어를 지우고 진천 전용 값으로 다시 고정합니다.
        try {
            meta.removeAttributeModifier(Attribute.ATTACK_SPEED);
        } catch (RuntimeException ignored) {
            // 무시
        }
        try {
            meta.removeAttributeModifier(Attribute.ATTACK_DAMAGE);
        } catch (RuntimeException ignored) {
            // 무시
        }
        double damageModifier = cfg().egoWeaponDouble(egoId, "attack.damage-modifier", 11.0);
        double speedModifier = cfg().egoWeaponDouble(egoId, "attack.attack-speed-modifier", -3.12);
        meta.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(
                MODIFIER_JINCHEON_DAMAGE, damageModifier,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        meta.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
                MODIFIER_JINCHEON_SPEED, speedModifier,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
    }

    // ------------------------------------------------------------------
    // 에고 아이템 3종 (재료 · 파편 · 각성석)
    // ------------------------------------------------------------------

    /** 에고 아이템 1종 1개. itemType: material | fragment | stone | select_ticket. */
    public ItemStack createItem(String itemType, int amount) {
        String type = normalizeItemType(itemType);
        RpgConfig c = cfg();
        int costWeapon = c.egoSwordMaterialCost();
        int costStone = c.egoStoneFragmentCost();
        List<String> lore = switch (type) {
            case ITEM_SELECT_TICKET -> List.of(
                    "<gray>우클릭하면 활성 에고 무기 5종 중 <white>원하는 1자루</white>를 고르는 창이 열립니다.</gray>",
                    "<gray>선택 즉시 교환권 1장이 소모되고 무기 1자루를 받습니다.</gray>",
                    "<gray>무한의 탑 10층 최초 1회 클리어 보상으로 받습니다.</gray>",
                    "<dark_gray>PDC 서명이 붙은 RoyRPG 전용 아이템 (roymc:ego_item_type = select_ticket)</dark_gray>");
            case ITEM_FRAGMENT -> List.of(
                    "<gray>" + costStone + "개를 모아 대장장이에게 가져가면 <white>각성석 1개</white>로 바꿉니다.</gray>",
                    "<gray>교환 비율: 파편 <yellow>" + costStone + "개</yellow> → 각성석 1개</gray>",
                    "<gray>무한의 탑 5층 단위 보스가 떨어뜨립니다.</gray>",
                    "<dark_gray>PDC 서명이 붙은 RoyRPG 전용 아이템 (roymc:ego_item_type)</dark_gray>");
            case ITEM_STONE -> List.of(
                    "<gray>강화 모루에서 <white>에고 무기 강화</white>에 1개씩 사용합니다.</gray>",
                    "<gray>강화 실패 시에도 1개가 소모되며, 단계는 내려가지 않습니다.</gray>",
                    "<dark_gray>PDC 서명이 붙은 RoyRPG 전용 아이템 (roymc:ego_item_type)</dark_gray>");
            default -> List.of(
                    "<gray>대장장이에게 가져가면 <white>에고 무기 5종</white> 중 하나를 만듭니다.</gray>",
                    "<gray>제작 비율: 재료 <yellow>" + costWeapon + "개</yellow> → 에고 무기 1자루</gray>",
                    "<gray>무한의 탑 10층 최초 돌파 보상으로 받습니다.</gray>",
                    "<dark_gray>PDC 서명이 붙은 RoyRPG 전용 아이템 (roymc:ego_item_type)</dark_gray>");
        };
        ItemStack item = ItemUtil.create(c.egoItemMaterial(type), Math.max(1, amount),
                c.egoItemName(type), lore, true, -1, false, Map.of());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(PDC_EGO_ITEM_TYPE, PersistentDataType.STRING, type);
            applyItemModel(meta, c.egoItemModel(type));
            item.setItemMeta(meta);
        }
        return item;
    }

    /** 에고 아이템 {@code amount}개를 스택 크기에 맞춰 나눠 만듭니다. */
    public List<ItemStack> createItemStacks(String itemType, int amount) {
        String type = normalizeItemType(itemType);
        if (amount <= 0) {
            return List.of();
        }
        ItemStack prototype = createItem(type, 1);
        int maxStack = Math.max(1, prototype.getType().getMaxStackSize());
        return ItemUtil.splitStack(prototype, amount, maxStack);
    }

    /** 메시지용 평문 이름. */
    public String itemPlainName(String itemType) {
        return Msg.plain(Msg.parse(cfg().egoItemName(normalizeItemType(itemType)), Map.of()));
    }

    // ------------------------------------------------------------------
    // 0.14.0 에고 무기 선택 교환권
    // ------------------------------------------------------------------

    /** 에고 무기 선택 교환권 1장. */
    public ItemStack createSelectTicketOne() {
        return createItem(ITEM_SELECT_TICKET, 1);
    }

    /** 에고 무기 선택 교환권 {@code amount}장을 스택 크기에 맞춰 나눠 만듭니다. */
    public List<ItemStack> createSelectTicketStacks(int amount) {
        return createItemStacks(ITEM_SELECT_TICKET, amount);
    }

    /** 아이템이 에고 무기 선택 교환권인지. */
    public boolean isSelectTicket(ItemStack item) {
        return isEgoItemType(item, ITEM_SELECT_TICKET);
    }

    /** 인벤토리(보관 36 + 핫바 + 보조손 + 갑옷)의 에고 무기 선택 교환권 수. */
    public int countSelectTickets(Player player) {
        return countItem(player, ITEM_SELECT_TICKET);
    }

    // ------------------------------------------------------------------
    // 판별 · 조회
    // ------------------------------------------------------------------

    public static String normalizeEgoId(String egoId) {
        EgoWeapon def = EgoWeapon.byIdOrNull(egoId);
        return def == null ? RpgConfig.EGO_FLAME_SWORD : def.id();
    }

    public static String normalizeItemType(String itemType) {
        if (itemType == null) {
            return ITEM_MATERIAL;
        }
        return switch (itemType.trim().toLowerCase(java.util.Locale.ROOT)) {
            case ITEM_FRAGMENT, "파편" -> ITEM_FRAGMENT;
            case ITEM_STONE, "각성석" -> ITEM_STONE;
            case ITEM_SELECT_TICKET, "ticket", "교환권", "선택교환권", "선택 교환권" -> ITEM_SELECT_TICKET;
            default -> ITEM_MATERIAL;
        };
    }

    private static boolean hasString(ItemStack item, NamespacedKey key) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        try {
            return meta.getPersistentDataContainer().has(key, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 0.10.x 호환 이름 — 에고 무기 4종 공통 판별. */
    public boolean isEgoSword(ItemStack item) {
        return isEgoWeapon(item);
    }

    /**
     * 0.11.0: 에고 무기(적염도·천뢰부·빙월궁·진천)인지 판별.
     * 기존 적염도 PDC {@code ego_type = "sword"}와 신규 {@code ego_type = "weapon"} 모두 인정합니다.
     */
    public boolean isEgoWeapon(ItemStack item) {
        if (item == null || item.getType().isAir() || !hasString(item, PDC_EGO_ID)) {
            return false;
        }
        String type = rawString(item, PDC_EGO_TYPE);
        if (TYPE_SWORD.equals(type) || TYPE_WEAPON.equals(type)) {
            return true;
        }
        // 0.11.0: ego_type이 비어 있더라도 ego_id가 알려진 에고 무기면 인정합니다(구버전·수동 편집 대비).
        String id = rawString(item, PDC_EGO_ID);
        return id != null && EgoWeapon.byIdOrNull(id) != null;
    }

    /** 에고 무기·에고 아이템 3종 중 하나인지. */
    public boolean isEgoItem(ItemStack item) {
        return isEgoWeapon(item) || itemType(item) != null;
    }

    public String egoId(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        String id = rawString(item, PDC_EGO_ID);
        return id == null || id.isBlank() ? null : id;
    }

    /** 0.11.0: 아이템이 지정 에고 무기인지. */
    public boolean isEgoWeapon(ItemStack item, String egoId) {
        return isEgoWeapon(item) && egoId != null && egoId.equalsIgnoreCase(egoId(item));
    }

    public String egoType(ItemStack item) {
        return rawString(item, PDC_EGO_TYPE);
    }

    public int level(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return 0;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return 0;
        }
        try {
            Integer value = meta.getPersistentDataContainer().get(PDC_EGO_LEVEL, PersistentDataType.INTEGER);
            return value == null ? 0 : Math.max(0, value);
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    public String egoUidRaw(ItemStack item) {
        return rawString(item, PDC_EGO_UID);
    }

    public UUID egoUuid(ItemStack item) {
        String raw = egoUidRaw(item);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** 귀속 플레이어 UUID 문자열 (미귀속이면 빈 문자열). */
    public String ownerUuidRaw(ItemStack item) {
        String raw = rawString(item, PDC_OWNER_UUID);
        return raw == null ? "" : raw;
    }

    public UUID ownerUuid(ItemStack item) {
        String raw = ownerUuidRaw(item);
        if (raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public boolean isBound(ItemStack item) {
        return isEgoWeapon(item) && !ownerUuidRaw(item).isBlank();
    }

    /** 에고 아이템 종류 (material|fragment|stone), 아니면 null. */
    public String itemType(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        String type = rawString(item, PDC_EGO_ITEM_TYPE);
        if (type == null) {
            return null;
        }
        return switch (type) {
            case ITEM_MATERIAL, ITEM_FRAGMENT, ITEM_STONE, ITEM_SELECT_TICKET -> type;
            default -> null;
        };
    }

    public boolean isEgoItemType(ItemStack item, String itemType) {
        return itemType != null && itemType.equals(itemType(item));
    }

    private static String rawString(ItemStack item, NamespacedKey key) {
        if (item == null || item.getType().isAir()) {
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

    // ------------------------------------------------------------------
    // 인벤토리 개수 / 소모
    // ------------------------------------------------------------------

    /** 인벤토리(보관 36칸 + 핫바 + 보조손 + 갑옷칸 전체)의 에고 아이템 개수. */
    public int countItem(Player player, String itemType) {
        if (player == null || player.getInventory() == null) {
            return 0;
        }
        String type = normalizeItemType(itemType);
        int total = 0;
        int size = player.getInventory().getSize();
        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack != null && isEgoItemType(stack, type)) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    /** 에고 아이템 {@code amount}개를 인벤토리에서 소모합니다. 부족하면 false(변경 없음). */
    public boolean consumeItem(Player player, String itemType, int amount) {
        if (player == null || player.getInventory() == null || amount <= 0) {
            return false;
        }
        if (countItem(player, itemType) < amount) {
            return false;
        }
        String type = normalizeItemType(itemType);
        int remaining = amount;
        int size = player.getInventory().getSize();
        for (int slot = 0; slot < size && remaining > 0; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack == null || !isEgoItemType(stack, type)) {
                continue;
            }
            int take = Math.min(remaining, stack.getAmount());
            remaining -= take;
            if (take >= stack.getAmount()) {
                player.getInventory().setItem(slot, null);
            } else {
                stack.setAmount(stack.getAmount() - take);
                player.getInventory().setItem(slot, stack);
            }
        }
        return remaining == 0;
    }

    public static String trimNumber(double value) {
        if (Math.abs(value - Math.rint(value)) < 1E-6) {
            return String.valueOf((long) Math.rint(value));
        }
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }
}
