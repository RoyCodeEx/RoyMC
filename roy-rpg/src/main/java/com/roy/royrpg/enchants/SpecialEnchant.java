package com.roy.royrpg.enchants;

import com.roy.royrpg.ego.EgoWeapon;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * RoyRPG 특수 인챈트 20종.
 * <ul>
 *   <li>1차(007 MVP, 0.1.0) 10종 — 무기 6 + 방어구 4</li>
 *   <li>2차(0.3.0) 10종 — 무기 5(빙결·검기 증폭·파쇄·화염폭·급소) + 방어구 5(2단 점프·착지 충격파·보호막·허기 절약·경보)</li>
 * </ul>
 * {@code trigger=true}는 "발동형"(타격·착탄·입력 등 이벤트로 발동) 인챈트로, 아이템당 발동형 개수 상한
 * ({@code enchants.max-trigger-per-item})에 포함됩니다.
 */
public enum SpecialEnchant {
    // ---- 1차 (0.1.0) 10종 ----
    LIFESTEAL("lifesteal", "흡혈", false, "검·도끼",
            "타격 시 체력을 소량 회복합니다. (내부 쿨타임 1초 · 철퇴 제외)"),
    LIGHTNING("lightning", "번개 일격", true, "검·도끼",
            "확률로 피해 없는 낙뢰를 일으킵니다. (내부 쿨타임 3초 · 철퇴 제외)"),
    ASCEND("ascend", "승천", true, "철퇴",
            "적을 공중으로 띄워 낙하 피해를 줍니다. (보스·길들인 동물·주민·이름표·플레이어 제외)"),
    MARK("mark", "표식", true, "활·석궁",
            "맞힌 대상이 발광하고 받는 피해가 소폭 증가합니다. (발광은 전원 공유)"),
    FROST_ARROW("frost_arrow", "냉기 화살", true, "활",
            "착탄 지점에 둔화 장판을 만듭니다. (보호 구역 비활성)"),
    PULL("pull", "견인", true, "창",
            "적을 앞 2.6블록까지 끌어당깁니다. (삼지창·보스·중량 몹 제외 · 급소와 상호 배타)"),
    NIGHT_VISION("night_vision", "야간 투시", false, "투구",
            "어두운 곳에서만 약한 야간 투시를 줍니다."),
    HEALTH("health", "생명력", false, "흉갑",
            "최대 체력이 2하트(+4) 증가합니다."),
    JUMP("jump", "도약", false, "바지",
            "점프 높이가 소폭 증가합니다."),
    SPEED("speed", "신속", false, "신발",
            "이동 속도가 8% 증가합니다. (피격 후 5초 동안 비활성 · 2단 점프/착지 충격파와 상호 배타)"),

    // ---- 2차 (0.3.0) 10종 ----
    FROST("frost", "빙결", true, "검·도끼",
            "타격 시 대상을 둔화시키고 냉기 파편을 터뜨립니다. (PvE 전용 · 대상별 재적용 5초)"),
    SLASH_AMP("slash_amp", "검기 증폭", false, "검",
            "검기 스킬의 사거리·피해·폭이 커지고 참격 이펙트가 강화됩니다. (PvE 전용 기본)"),
    SHATTER("shatter", "파쇄", true, "도끼",
            "적에게 추가 피해를 주고 파편을 터뜨립니다. PvP 허용 시 방패 쿨다운을 연장합니다. (PvE 전용 기본)"),
    FLAME_BLAST("flame_blast", "화염폭", true, "석궁",
            "화살이 착탄하면 반경 폭발 피해를 줍니다. 다중 사격은 가운데 1발만. (지형 파괴 없음 · PvE 전용 · 보호 구역 비활성)"),
    VITAL_POINT("vital_point", "급소", true, "창",
            "3.5블록 이상 떨어진 적을 찌르면 피해가 커집니다. (견인과 상호 배타 · PvE 전용 기본)"),
    DOUBLE_JUMP("double_jump", "2단 점프", false, "신발",
            "공중에서 점프를 한 번 더 눌러 다시 도약합니다. (착지 전 1회 · 신속과 상호 배타)"),
    LANDING_SHOCKWAVE("landing_shockwave", "착지 충격파", true, "신발",
            "2단 점프 후 또는 높은 곳에서 착지하면 주변 몹에게 충격파 피해와 넉백을 줍니다. (PvE 전용 · 보호 구역 비활성)"),
    BARRIER("barrier", "보호막", false, "흉갑",
            "30초마다 흡수 하트 2개(+4)를 부여합니다."),
    HUNGER_SAVER("hunger_saver", "허기 절약", false, "바지",
            "달리기·점프·걷기의 허기 소모가 35% 줄어듭니다."),
    ALERT("alert", "경보", true, "투구",
            "적대 몹이 반경 12블록 안에 들어오면 나에게만 보이는 파티클과 소리로 알려 줍니다. (15초 침묵)");

    private final String id;
    private final String displayName;
    private final boolean trigger;
    private final String slots;
    private final String description;

    SpecialEnchant(String id, String displayName, boolean trigger, String slots, String description) {
        this.id = id;
        this.displayName = displayName;
        this.trigger = trigger;
        this.slots = slots;
        this.description = description;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public boolean isTrigger() {
        return trigger;
    }

    public String slots() {
        return slots;
    }

    public String description() {
        return description;
    }

    /** config.yml 경로에 쓰는 키(0.3.0 2차 인챈트는 하이픈 형식, 기존 1차 id는 config 키와 같은 언더스코어). */
    public String configKey() {
        return switch (this) {
            case FROST_ARROW -> "frost-arrow";
            case NIGHT_VISION -> "night-vision";
            case SLASH_AMP -> "slash-amp";
            case FLAME_BLAST -> "flame-blast";
            case VITAL_POINT -> "vital-point";
            case DOUBLE_JUMP -> "double-jump";
            case LANDING_SHOCKWAVE -> "landing-shockwave";
            case HUNGER_SAVER -> "hunger-saver";
            default -> id;
        };
    }

    /**
     * 0.11.0: 아이템 기준 적용 가능 판정.
     * {@code SHATTER}(파쇄)는 기존처럼 도끼에만 적용되며, <b>예외적으로 {@code ego_id = "jincheon"}인 진천에만</b>
     * 허용됩니다. 바닐라 검·적염도·천뢰부·빙월궁은 종전과 동일하게 차단됩니다.
     */
    public boolean matches(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        if (this == SHATTER && EgoWeapon.isJincheonItem(item)) {
            return true;
        }
        return matches(item.getType());
    }

    public boolean matches(Material material) {
        if (material == null || material.isAir()) {
            return false;
        }
        String name = material.name();
        return switch (this) {
            case LIFESTEAL, LIGHTNING, FROST -> name.endsWith("_SWORD") || name.endsWith("_AXE");
            case ASCEND -> material == Material.MACE;
            case MARK -> material == Material.BOW || material == Material.CROSSBOW;
            case FROST_ARROW -> material == Material.BOW;
            case PULL, VITAL_POINT -> name.endsWith("_SPEAR");
            case NIGHT_VISION, ALERT -> name.endsWith("_HELMET") || material == Material.TURTLE_HELMET;
            case HEALTH, BARRIER -> name.endsWith("_CHESTPLATE");
            case JUMP, HUNGER_SAVER -> name.endsWith("_LEGGINGS");
            case SPEED, DOUBLE_JUMP, LANDING_SHOCKWAVE -> name.endsWith("_BOOTS");
            case SLASH_AMP -> name.endsWith("_SWORD");
            case SHATTER -> name.endsWith("_AXE");
            case FLAME_BLAST -> material == Material.CROSSBOW;
        };
    }

    public static SpecialEnchant fromId(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        String trimmed = id.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        for (SpecialEnchant enchant : values()) {
            if (enchant.id.equals(lower) || enchant.name().equalsIgnoreCase(trimmed) || enchant.displayName.equals(trimmed)) {
                return enchant;
            }
        }
        return null;
    }
}
