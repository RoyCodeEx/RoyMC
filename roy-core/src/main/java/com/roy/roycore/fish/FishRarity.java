package com.roy.roycore.fish;

/**
 * RoyCore 1.8.1 — 낚은 물고기 등급(일반 / 대어 / 전설어).
 *
 * <p>어종별 길이 범위 안에서의 위치 비율로 정해집니다:
 * {@code big-percentile}(기본 0.90) 이상 = 대어, {@code legendary-percentile}(기본 0.98) 이상 = 전설어.</p>
 */
public enum FishRarity {
    NORMAL("일반", "fish-rarity-normal", "<white>일반</white>"),
    BIG("대어", "fish-rarity-big", "<gold><bold>대어</bold></gold>"),
    LEGENDARY("전설어", "fish-rarity-legendary", "<light_purple><bold>전설어</bold></light_purple>");

    private final String displayName;
    private final String messageKey;
    private final String defaultMini;

    FishRarity(String displayName, String messageKey, String defaultMini) {
        this.displayName = displayName;
        this.messageKey = messageKey;
        this.defaultMini = defaultMini;
    }

    public String displayName() {
        return displayName;
    }

    /** config.yml messages.* 키 (색 포함 MiniMessage). */
    public String messageKey() {
        return messageKey;
    }

    /** config에 키가 없을 때 쓰는 기본 MiniMessage. */
    public String defaultMini() {
        return defaultMini;
    }

    /** 대어 이상(대어·전설어)인지. */
    public boolean isBig() {
        return this == BIG || this == LEGENDARY;
    }
}
