package com.roy.royrpg.job;

import java.util.Locale;
import org.bukkit.Material;

/** 보조직업 5종 (008-1 4종 + 0.4.0 농부). */
public enum JobType {
    LUMBERJACK("lumberjack", "벌목꾼", "도끼", Material.IRON_AXE),
    MINER("miner", "광부", "곡괭이", Material.IRON_PICKAXE),
    EXCAVATOR("excavator", "발굴가", "삽", Material.IRON_SHOVEL),
    FISHER("fisher", "낚시꾼", "낚싯대", Material.FISHING_ROD),
    FARMER("farmer", "농부", "괭이", Material.IRON_HOE);

    private final String id;
    private final String displayName;
    private final String toolName;
    private final Material icon;

    JobType(String id, String displayName, String toolName, Material icon) {
        this.id = id;
        this.displayName = displayName;
        this.toolName = toolName;
        this.icon = icon;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String toolName() {
        return toolName;
    }

    /** 0.4.0: /roy 보조직업 GUI 아이콘. */
    public Material icon() {
        return icon;
    }

    public static JobType fromId(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String trimmed = input.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        for (JobType job : values()) {
            if (job.id.equals(lower) || job.name().equalsIgnoreCase(trimmed) || job.displayName.equals(trimmed)) {
                return job;
            }
        }
        // 흔한 축약어
        return switch (lower) {
            case "lumber", "wood", "벌목" -> LUMBERJACK;
            case "mine", "mining", "광산", "채굴" -> MINER;
            case "excavate", "dig", "발굴" -> EXCAVATOR;
            case "fish", "fishing", "낚시" -> FISHER;
            case "farm", "farming", "농사", "재배", "작물" -> FARMER;
            default -> null;
        };
    }
}
