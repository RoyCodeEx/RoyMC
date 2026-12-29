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
 * 0.10.0 화염 에고 무기·아이템 3종 생성/판별 팩토리.
 *
 * <p>모든 PDC 키는 {@code roymc:} 네임스페이스입니다.</p>
 * <ul>
 *   <li>{@code roymc:ego_id} — 에고 ID ({@code "flame_sword"})</li>
 *   <li>{@code roymc:ego_type} — {@code "sword"}</li>
 *   <li>{@code roymc:ego_level} — 강화 단계 (0~5, INTEGER)</li>
 *   <li>{@code roymc:ego_uid} — 아이템 고유 UUID (STRING)</li>
 *   <li>{@code roymc:owner_uuid} — 귀속된 플레이어 UUID (STRING, 미귀속이면 빈 문자열)</li>
 *   <li>{@code roymc:ego_item_type} — {@code "material"} / {@code "fragment"} / {@code "stone"}</li>
 * </ul>
 *
 * <p>item_model 3단계: 0~2강 {@code roymc:ego_sword_01} · 3~4강 {@code roymc:ego_sword_01_t1} ·
 * 5강 {@code roymc:ego_sword_01_t2}. 리소스팩을 적용하지 않아도 바닐라 검으로 정상 동작합니다.</p>
 *
 * <p>타격 사거리: {@code ego.weapons.flame_sword.reach-bonus}(기본 2.0) → Paper 26.3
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

    /** 타격 사거리 AttributeModifier 키 (roymc:ego_reach_bonus). */
    public static final NamespacedKey MODIFIER_REACH = new NamespacedKey(NS, "ego_reach_bonus");

    public static final String TYPE_SWORD = "sword";
    public static final String ITEM_MATERIAL = "material";
    public static final String ITEM_FRAGMENT = "fragment";
    public static final String ITEM_STONE = "stone";

    private static final String SEPARATOR = "<dark_gray>──────────────────</dark_gray>";

    private final RoyRPGPlugin plugin;

    public EgoItemFactory(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    private RpgConfig cfg() {
        return plugin.rpgConfig();
    }

    // ------------------------------------------------------------------
    // 에고 검
    // ------------------------------------------------------------------

    /** 화염 에고 검 1자루 (새 ego_uid · 지정 단계 · 지정 귀속 상태). */
    public ItemStack createSword(String egoId, int level, String ownerUuid) {
        return createSword(egoId, clampLevel(egoId, level), ownerUuid, UUID.randomUUID());
    }

    /** 화염 에고 검 1자루 (ego_uid 지정). */
    public ItemStack createSword(String egoId, int level, String ownerUuid, UUID egoUid) {
        String id = normalizeEgoId(egoId);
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
        pdc.set(PDC_EGO_TYPE, PersistentDataType.STRING, TYPE_SWORD);
        pdc.set(PDC_EGO_LEVEL, PersistentDataType.INTEGER, safeLevel);
        pdc.set(PDC_EGO_UID, PersistentDataType.STRING, uid.toString());
        pdc.set(PDC_OWNER_UUID, PersistentDataType.STRING, owner);
        // 0.10.3: 에고 검은 내구도 무한(setUnbreakable) + 강화 단계별 glint(0~2강 OFF · 3강 이상 ON)
        applyUnbreakable(meta);
        applyAuraGlint(meta, safeLevel);
        applyItemModel(meta, cfg().egoItemModel(id, cfg().egoModelTier(safeLevel)));
        applyReachModifier(meta, id);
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
     * 0.10.3: 이미 만들어진 에고 검(구버전 포함)의 내구도 무한·피해 0·단계별 glint를 제자리에서 보정합니다.
     * 강화·귀속·평타(allowUse) 시 호출되며, 바뀐 내용이 있으면 true를 반환합니다.
     */
    public boolean ensureSwordState(ItemStack sword) {
        if (!isEgoSword(sword)) {
            return false;
        }
        ItemMeta meta = sword.getItemMeta();
        if (meta == null) {
            return false;
        }
        int level = level(sword);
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
            sword.setItemMeta(meta);
        }
        return changed;
    }

    /** 기존 에고 검 ItemStack의 표시·item_model·PDC를 현재 PDC 값 기준으로 다시 만듭니다(제자리 갱신). */
    public ItemStack refreshSword(ItemStack sword) {
        if (!isEgoSword(sword)) {
            return sword;
        }
        String egoId = egoId(sword);
        int level = level(sword);
        String owner = ownerUuidRaw(sword);
        UUID uid = egoUuid(sword);
        ItemStack fresh = createSword(egoId, level, owner, uid == null ? UUID.randomUUID() : uid);
        sword.setType(fresh.getType());
        sword.setItemMeta(fresh.getItemMeta());
        return sword;
    }

    /** 강화 단계를 바꾸고 표시를 갱신합니다. */
    public ItemStack setLevel(ItemStack sword, int level) {
        if (!isEgoSword(sword)) {
            return sword;
        }
        String id = egoId(sword);
        int safeLevel = clampLevel(id, level);
        ItemMeta meta = sword.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(PDC_EGO_LEVEL, PersistentDataType.INTEGER, safeLevel);
            sword.setItemMeta(meta);
        }
        return refreshSword(sword);
    }

    /** 귀속 플레이어를 기록하고 표시를 갱신합니다. */
    public ItemStack bindOwner(ItemStack sword, UUID owner) {
        if (!isEgoSword(sword) || owner == null) {
            return sword;
        }
        ItemMeta meta = sword.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(PDC_OWNER_UUID, PersistentDataType.STRING, owner.toString());
            sword.setItemMeta(meta);
        }
        return refreshSword(sword);
    }

    private int clampLevel(String egoId, int level) {
        int max = cfg().egoMaxLevel(egoId);
        return Math.max(0, Math.min(max, level));
    }

    /** 이름 + (1강 이상) {@code +N} 접미사. */
    public String swordDisplayName(String egoId, int level) {
        String base = cfg().egoSwordName(normalizeEgoId(egoId));
        return level > 0 ? base + " <gold>+" + level + "</gold>" : base;
    }

    /** 메시지용 평문 이름 (MiniMessage 색상 제거 · 단계 접미사 없음). */
    public String swordPlainName(String egoId) {
        return Msg.plain(Msg.parse(cfg().egoSwordName(normalizeEgoId(egoId)), Map.of()));
    }

    private List<String> buildLore(String egoId, int level, String ownerUuid) {
        RpgConfig c = cfg();
        RpgConfig cfg = c;
        int max = cfg.egoMaxLevel(egoId);
        int attackBonus = cfg.egoAttackBonusAt(egoId, level);
        int cooldownPercent = (int) Math.round((1.0 - cfg.egoCooldownMultiplier(egoId, level)) * 100.0);
        double reach = cfg.egoReachBonus(egoId);
        int required = cfg.egoRequiredLevel(egoId);
        int pathLen = (int) Math.round(cfg.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "length", 5.0));
        double pathSec = cfg.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_PATH, "duration-seconds", 3.0);
        double whirlRadius = cfg.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "radius", 3.5);
        double whirlSec = cfg.egoSkillDouble(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "duration-seconds", 2.5);
        int rotations = cfg.egoSkillInt(egoId, RpgConfig.EGO_SKILL_FLAME_WHIRLWIND, "rotations", 3);

        String ownerLine = ownerUuid == null || ownerUuid.isBlank()
                ? "<gray>귀속: <white>미귀속</white></gray> <dark_gray>(처음 사용하는 플레이어에게 귀속됩니다)</dark_gray>"
                : "<gray>귀속: <aqua>" + ownerDisplayName(ownerUuid) + "</aqua></gray>";

        List<String> lore = new ArrayList<>();
        lore.add("<gold>등급: <bold>에고</bold></gold>");
        lore.add("<dark_gray>에고 무기 · 화염</dark_gray>");
        lore.add("<gray>강화 단계: <gold>" + level + " / " + max + "</gold></gray>");
        lore.add(ownerLine);
        lore.add("<gray>추가 공격력: <red>+" + attackBonus + "</red></gray>");
        lore.add("<gray>쿨타임 감소: <aqua>-" + cooldownPercent + "%</aqua></gray>");
        if (reach > 0.0) {
            lore.add("<gray>사거리: <yellow>+" + trimNumber(reach) + "블록</yellow></gray>");
        }
        lore.add(SEPARATOR);
        lore.add("<gold>[좌클릭] " + skillDisplayName(RpgConfig.EGO_SKILL_FLAME_PATH) + "</gold> <gray>— 전방 "
                + pathLen + "블록 불길 장판 " + trimNumber(pathSec) + "초</gray>");
        lore.add("<gold>[우클릭] " + skillDisplayName(RpgConfig.EGO_SKILL_FLAME_WHIRLWIND) + "</gold> <gray>— 반경 "
                + trimNumber(whirlRadius) + "블록 " + rotations + "바퀴 · " + trimNumber(whirlSec) + "초 (Shift 취소)</gray>");
        lore.add("<gray>일반 공격: 화염 속성 (발화 + 추가 피해)</gray>");
        lore.add("<gray>착용 조건: 검 숙련도 <yellow>Lv." + required + "</yellow> 이상</gray>");
        lore.add("<gray>강화: 강화 모루에서 각성석 1개로 시도 (최대 " + max + "강)</gray>");
        return lore;
    }

    public String skillDisplayName(String skillKey) {
        if (RpgConfig.EGO_SKILL_FLAME_WHIRLWIND.equals(skillKey)) {
            return Msg.plain(Msg.raw(plugin, "ego-skill-flame-whirlwind", Map.of()));
        }
        return Msg.plain(Msg.raw(plugin, "ego-skill-flame-path", Map.of()));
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

    // ------------------------------------------------------------------
    // 에고 아이템 3종 (재료 · 파편 · 각성석)
    // ------------------------------------------------------------------

    /** 에고 아이템 1종 1개. itemType: material | fragment | stone. */
    public ItemStack createItem(String itemType, int amount) {
        String type = normalizeItemType(itemType);
        RpgConfig c = cfg();
        int costSword = c.egoSwordMaterialCost();
        int costStone = c.egoStoneFragmentCost();
        List<String> lore = switch (type) {
            case ITEM_FRAGMENT -> List.of(
                    "<gray>5개를 모아 대장장이에게 가져가면 <white>각성석 1개</white>로 바꿉니다.</gray>",
                    "<gray>교환 비율: 파편 <yellow>" + costStone + "개</yellow> → 각성석 1개</gray>",
                    "<gray>무한의 탑 5층 단위 보스가 떨어뜨립니다.</gray>",
                    "<dark_gray>PDC 서명이 붙은 RoyRPG 전용 아이템 (roymc:ego_item_type)</dark_gray>");
            case ITEM_STONE -> List.of(
                    "<gray>강화 모루에서 <white>에고 검 강화</white>에 1개씩 사용합니다.</gray>",
                    "<gray>강화 실패 시에도 1개가 소모되며, 단계는 내려가지 않습니다.</gray>",
                    "<dark_gray>PDC 서명이 붙은 RoyRPG 전용 아이템 (roymc:ego_item_type)</dark_gray>");
            default -> List.of(
                    "<gray>대장장이에게 가져가면 <white>" + swordPlainName(RpgConfig.EGO_FLAME_SWORD) + "</white>를 만듭니다.</gray>",
                    "<gray>제작 비율: 재료 <yellow>" + costSword + "개</yellow> → " + swordPlainName(RpgConfig.EGO_FLAME_SWORD) + " 1자루</gray>",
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
    // 판별 · 조회
    // ------------------------------------------------------------------

    public static String normalizeEgoId(String egoId) {
        return egoId == null || egoId.isBlank() ? RpgConfig.EGO_FLAME_SWORD : egoId.trim().toLowerCase(java.util.Locale.ROOT);
    }

    public static String normalizeItemType(String itemType) {
        if (itemType == null) {
            return ITEM_MATERIAL;
        }
        return switch (itemType.trim().toLowerCase(java.util.Locale.ROOT)) {
            case ITEM_FRAGMENT, "파편" -> ITEM_FRAGMENT;
            case ITEM_STONE, "각성석" -> ITEM_STONE;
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

    public boolean isEgoSword(ItemStack item) {
        if (item == null || item.getType().isAir() || !hasString(item, PDC_EGO_ID)) {
            return false;
        }
        String type = rawString(item, PDC_EGO_TYPE);
        return TYPE_SWORD.equals(type);
    }

    /** 에고 검·에고 아이템 3종 중 하나인지. */
    public boolean isEgoItem(ItemStack item) {
        return isEgoSword(item) || itemType(item) != null;
    }

    public String egoId(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        String id = rawString(item, PDC_EGO_ID);
        return id == null || id.isBlank() ? null : id;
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
        return isEgoSword(item) && !ownerUuidRaw(item).isBlank();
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
            case ITEM_MATERIAL, ITEM_FRAGMENT, ITEM_STONE -> type;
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
