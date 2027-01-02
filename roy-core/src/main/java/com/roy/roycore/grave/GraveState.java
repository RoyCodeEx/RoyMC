package com.roy.roycore.grave;

/** 1.8.2 자체 묘비 상태. roycore_graves.state 문자열과 1:1 대응합니다. */
public enum GraveState {
    OPEN,
    CLAIMING,
    CLAIMED,
    MIGRATED,
    EXPIRED,
    QUARANTINE;

    public static GraveState parse(String raw) {
        if (raw == null) {
            return OPEN;
        }
        try {
            return valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return OPEN;
        }
    }
}
