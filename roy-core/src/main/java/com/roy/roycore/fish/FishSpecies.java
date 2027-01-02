package com.roy.roycore.fish;

import java.util.Locale;
import org.bukkit.Material;

/**
 * RoyCore 1.8.1 — 낚시 대어(cm) 기록 대상 어종 4종.
 *
 * <p>기본 길이 범위는 현실감 있게 잡았고, config.yml {@code fishing.species.<ID>.min-cm / max-cm}로
 * 덮어쓸 수 있습니다.</p>
 */
public enum FishSpecies {
    COD("COD", "대구", Material.COD, 25.0, 120.0),
    SALMON("SALMON", "연어", Material.SALMON, 30.0, 130.0),
    TROPICAL_FISH("TROPICAL_FISH", "열대어", Material.TROPICAL_FISH, 5.0, 35.0),
    PUFFERFISH("PUFFERFISH", "복어", Material.PUFFERFISH, 10.0, 45.0);

    private final String id;
    private final String displayName;
    private final Material material;
    private final double defaultMinCm;
    private final double defaultMaxCm;

    FishSpecies(String id, String displayName, Material material, double defaultMinCm, double defaultMaxCm) {
        this.id = id;
        this.displayName = displayName;
        this.material = material;
        this.defaultMinCm = defaultMinCm;
        this.defaultMaxCm = defaultMaxCm;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public Material material() {
        return material;
    }

    public double defaultMinCm() {
        return defaultMinCm;
    }

    public double defaultMaxCm() {
        return defaultMaxCm;
    }

    /** 대소문자·공백을 무시하고 어종을 찾습니다. 없으면 null. */
    public static FishSpecies fromId(String raw) {
        if (raw == null) {
            return null;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (FishSpecies species : values()) {
            if (species.id.equals(normalized)) {
                return species;
            }
        }
        return null;
    }

    /** 낚인 아이템 재질로 어종을 찾습니다. 대상 4종이 아니면 null. */
    public static FishSpecies fromMaterial(Material material) {
        if (material == null) {
            return null;
        }
        for (FishSpecies species : values()) {
            if (species.material == material) {
                return species;
            }
        }
        return null;
    }
}
