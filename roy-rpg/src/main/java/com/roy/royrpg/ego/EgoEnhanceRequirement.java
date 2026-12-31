package com.roy.royrpg.ego;

import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.mob.RoyMobHook;
import org.bukkit.inventory.ItemStack;

/**
 * 0.14.1 에고 무기 강화 재료 역할 분리 규칙.
 *
 * <ul>
 *   <li><b>에고 파편</b>({@code fragment}) — 무기 제작·각성석 교환용 (변경 없음).</li>
 *   <li><b>각성석</b>({@code stone}) — <b>1~3강</b>(현재 0·1·2강) 강화 전용.</li>
 *   <li><b>보스 전용 재료 4종</b>(RoyMob) — <b>4~5강</b>(현재 3·4강) 최종 각성 전용.
 *       적염도→염화의 핵(ember_core) · 진천→거신의 심장(colossus_heart) · 천뢰부→뇌신의 정수(storm_essence) ·
 *       빙월궁→빙결의 결정(frost_crystal).</li>
 *   <li><b>안전 폴백</b> — {@code RoyMob} 미설치이거나 {@code boss-material-id} 가 빈 무기(갓이터)는
 *       4~5강도 각성석을 씁니다. {@code ego.enhance.material-mode: legacy} 로 두면 0.14.0 이전 방식
 *       (모든 단계 각성석 · RoyMob {@code replace-awakening-stone=true} 면 전용 재료 허용)으로 돌아갑니다.</li>
 * </ul>
 */
public final class EgoEnhanceRequirement {
    public static final String MODE_TIER_SPLIT = "tier-split";
    public static final String MODE_LEGACY = "legacy";
    /** 0.14.1: 이 강화 목표 단계까지는 각성석 전용 (1~3강 = 현재 0/1/2강). 4강부터 보스 전용 재료. */
    public static final int STONE_TIER_MAX_LEVEL = 3;

    public enum Kind {
        STONE,
        BOSS_MATERIAL
    }

    /**
     * 이번 강화 시도에 필요한 재료 한 가지.
     *
     * @param kind         STONE(각성석) 또는 BOSS_MATERIAL(보스 전용 재료)
     * @param materialId   BOSS_MATERIAL 일 때 RoyMob 재료 ID(ember_core 등), STONE 이면 ""
     * @param plainName    안내 문구용 평문 이름 ("각성석" · "염화의 핵")
     * @param cost         시도 1회당 소모 수량 (무기별 {@code enhance.stone-cost})
     * @param legacyDual   legacy 모드에서 전용 재료로 각성석을 대체 허용할지 (RoyMob replace-awakening-stone=true)
     */
    public record Requirement(Kind kind, String materialId, String plainName, int cost, boolean legacyDual) {
        public boolean isBossMaterial() {
            return kind == Kind.BOSS_MATERIAL;
        }

        /** 이 아이템이 이번 강화의 재료에 해당하는 종류인지 (수량은 별도 검사). */
        public boolean matches(EgoItemFactory items, ItemStack stack, String egoId) {
            if (stack == null || stack.getType().isAir()) {
                return false;
            }
            if (kind == Kind.BOSS_MATERIAL) {
                return RoyMobHook.isMaterialId(stack, materialId);
            }
            if (items != null && items.isEgoItemType(stack, EgoItemFactory.ITEM_STONE)) {
                return true;
            }
            return legacyDual && RoyMobHook.replaceAwakeningStone() && RoyMobHook.isEgoMaterial(stack, egoId);
        }
    }

    private EgoEnhanceRequirement() {
    }

    /** {@code ego.enhance.material-mode: legacy} 인지. */
    public static boolean isLegacyMode(RpgConfig cfg) {
        return cfg != null && MODE_LEGACY.equals(cfg.egoEnhanceMaterialMode());
    }

    /** 각성석 평문 이름 ("✦ 각성석" → "각성석"). */
    public static String stonePlainName(EgoItemFactory items) {
        String raw = items == null ? "" : items.itemPlainName(EgoItemFactory.ITEM_STONE);
        String cleaned = raw == null ? "" : raw.replace("✦", "").trim();
        return cleaned.isEmpty() ? "각성석" : cleaned;
    }

    /**
     * RoyMob 재료 표시 이름 앞의 이모지·기호를 떼어낸 평문 이름 ("🔥 염화의 핵" → "염화의 핵").
     * 안내 문구(필요 재료: 염화의 핵 1개)와 도감("4~5강 재료: 염화의 핵")을 깔끔하게 보여 주기 위함입니다.
     */
    static String stripLeadingSymbols(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (Character.isLetterOrDigit(ch)) {
                return trimmed.substring(i).trim();
            }
        }
        return trimmed;
    }

    /** 이 무기의 4~5강이 정말 보스 전용 재료를 요구하는 상태인지 (boss-material-id 존재 + RoyMob 설치 + 알려진 재료 ID). */
    public static boolean bossMaterialActive(RpgConfig cfg, String egoId) {
        if (cfg == null) {
            return false;
        }
        String id = EgoWeapon.byId(egoId).id();
        String materialId = cfg.egoBossMaterialId(id);
        if (materialId.isBlank()) {
            return false;
        }
        return RoyMobHook.bossIdForMaterialId(materialId) != null;
    }

    /**
     * 안내 문구용 4~5강 보스 재료 이름 — RoyMob 이 있으면 RoyMob 재료 표시 이름(색 제거),
     * 없으면 무기 기본 이름(염화의 핵 등). boss-material-id 가 빈 무기(갓이터)면 "".
     */
    public static String bossMaterialDisplayName(RpgConfig cfg, String egoId) {
        if (cfg == null) {
            return "";
        }
        String id = EgoWeapon.byId(egoId).id();
        String materialId = cfg.egoBossMaterialId(id);
        if (materialId.isBlank()) {
            return "";
        }
        String bossId = RoyMobHook.bossIdForMaterialId(materialId);
        if (bossId != null) {
            String name = RoyMobHook.materialPlainName(bossId);
            if (name != null && !name.isBlank()) {
                String cleaned = stripLeadingSymbols(name);
                if (!cleaned.isEmpty()) {
                    return cleaned;
                }
            }
        }
        String fallback = EgoWeapon.byId(id).defaultBossMaterialName();
        return fallback == null ? "" : fallback;
    }

    /**
     * 현재 단계({@code currentLevel}강)에서 다음 단계로 갈 때 필요한 재료를 정합니다.
     *
     * @param cfg          RoyRPG 설정
     * @param items        에고 아이템 팩토리 (각성석 이름 조회)
     * @param egoId        에고 무기 ID
     * @param currentLevel 현재 강화 단계 (0~4)
     */
    public static Requirement resolve(RpgConfig cfg, EgoItemFactory items, String egoId, int currentLevel) {
        String id = EgoWeapon.byId(egoId).id();
        int cost = cfg.egoEnhanceStoneCost(id);
        String stoneName = stonePlainName(items);
        if (isLegacyMode(cfg)) {
            return new Requirement(Kind.STONE, "", stoneName, cost, true);
        }
        int targetLevel = currentLevel + 1;
        if (targetLevel > STONE_TIER_MAX_LEVEL) {
            String materialId = cfg.egoBossMaterialId(id);
            String bossId = bossMaterialActive(cfg, id) ? RoyMobHook.bossIdForMaterialId(materialId) : null;
            if (bossId != null) {
                String name = stripLeadingSymbols(RoyMobHook.materialPlainName(bossId));
                if (name == null || name.isBlank()) {
                    name = EgoWeapon.byId(id).defaultBossMaterialName();
                }
                return new Requirement(Kind.BOSS_MATERIAL, materialId, name, cost, false);
            }
            // RoyMob 미설치 · boss-material-id 빈 값(갓이터) · 알 수 없는 ID → 각성석으로 안전 폴백
        }
        return new Requirement(Kind.STONE, "", stoneName, cost, false);
    }
}
