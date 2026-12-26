package com.roy.royrpg.job;

import java.util.Locale;

/** 008-1 보조직업 4종. */
public enum JobType {
    LUMBERJACK("lumberjack", "벌목꾼", "도끼"),
    MINER("miner", "광부", "곡괭이"),
    EXCAVATOR("excavator", "발굴가", "삽"),
    FISHER("fisher", "낚시꾼", "낚싯대");

    private final String id;
    private final String displayName;
    private final String toolName;

    JobType(String id, String displayName, String toolName) {
        this.id = id;
        this.displayName = displayName;
        this.toolName = toolName;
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
            default -> null;
        };
    }
}
