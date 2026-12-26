package com.roy.royrpg.enchants;

import java.util.Locale;
import org.bukkit.Material;

/** 1차 구현 특수 인챈트 10종 (무기 6 + 방어구 4). 007 MVP 범위. */
public enum SpecialEnchant {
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
            "적을 앞 2.5~3블록까지 끌어당깁니다. (삼지창·보스·중량 몹 제외)"),
    NIGHT_VISION("night_vision", "야간 투시", false, "투구",
            "어두운 곳에서만 약한 야간 투시를 줍니다."),
    HEALTH("health", "생명력", false, "흉갑",
            "최대 체력이 2하트(+4) 증가합니다."),
    JUMP("jump", "도약", false, "바지",
            "점프 높이가 소폭 증가합니다."),
    SPEED("speed", "신속", false, "신발",
            "이동 속도가 8% 증가합니다. (피격 후 5초 동안 비활성)");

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

    public boolean matches(Material material) {
        if (material == null || material.isAir()) {
            return false;
        }
        String name = material.name();
        return switch (this) {
            case LIFESTEAL, LIGHTNING -> name.endsWith("_SWORD") || name.endsWith("_AXE");
            case ASCEND -> material == Material.MACE;
            case MARK -> material == Material.BOW || material == Material.CROSSBOW;
            case FROST_ARROW -> material == Material.BOW;
            case PULL -> name.endsWith("_SPEAR");
            case NIGHT_VISION -> name.endsWith("_HELMET") || material == Material.TURTLE_HELMET;
            case HEALTH -> name.endsWith("_CHESTPLATE");
            case JUMP -> name.endsWith("_LEGGINGS");
            case SPEED -> name.endsWith("_BOOTS");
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
