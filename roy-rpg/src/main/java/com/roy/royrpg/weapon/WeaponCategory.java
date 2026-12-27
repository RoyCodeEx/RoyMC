package com.roy.royrpg.weapon;

import org.bukkit.Material;

/** 007 확정안의 4개 무기 계열. */
public enum WeaponCategory {
    SWORD("sword", "검"),
    AXE_MACE("axe_mace", "도끼·철퇴"),
    BOW_CROSSBOW("bow_crossbow", "활·석궁"),
    SPEAR_TRIDENT("spear_trident", "창·삼지창");

    private final String id;
    private final String displayName;

    WeaponCategory(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    /**
     * 0.2.0 입력 그룹: 근접(SWORD·AXE_MACE)은 melee, 원거리·조준(BOW_CROSSBOW·SPEAR_TRIDENT)은 ranged.
     * 삼지창은 우클릭 투척이 있어 ranged 그룹으로 묶습니다.
     */
    public String inputGroup() {
        return switch (this) {
            case SWORD, AXE_MACE -> "melee";
            case BOW_CROSSBOW, SPEAR_TRIDENT -> "ranged";
        };
    }

    public boolean isRangedGroup() {
        return "ranged".equals(inputGroup());
    }

    public static WeaponCategory of(Material material) {
        if (material == null || material.isAir()) {
            return null;
        }
        String name = material.name();
        if (name.endsWith("_SWORD")) {
            return SWORD;
        }
        if (name.endsWith("_AXE") || material == Material.MACE) {
            return AXE_MACE;
        }
        if (material == Material.BOW || material == Material.CROSSBOW) {
            return BOW_CROSSBOW;
        }
        if (name.endsWith("_SPEAR") || material == Material.TRIDENT) {
            return SPEAR_TRIDENT;
        }
        return null;
    }

    public static WeaponCategory fromId(String id) {
        if (id == null) {
            return null;
        }
        String lower = id.toLowerCase(java.util.Locale.ROOT);
        for (WeaponCategory category : values()) {
            if (category.id.equals(lower) || category.name().equalsIgnoreCase(id)) {
                return category;
            }
        }
        return null;
    }

    public static boolean isSword(Material m) {
        return m != null && m.name().endsWith("_SWORD");
    }

    public static boolean isAxe(Material m) {
        return m != null && m.name().endsWith("_AXE");
    }

    public static boolean isMace(Material m) {
        return m == Material.MACE;
    }

    public static boolean isSpear(Material m) {
        return m != null && m.name().endsWith("_SPEAR");
    }

    public static boolean isTrident(Material m) {
        return m == Material.TRIDENT;
    }

    public static boolean isAxeOrMace(Material m) {
        return isAxe(m) || isMace(m);
    }
}
