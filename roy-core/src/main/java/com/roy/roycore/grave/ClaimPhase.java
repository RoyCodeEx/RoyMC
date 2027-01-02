package com.roy.roycore.grave;

/** 1.8.2 회수(CLAIMING) 3단계 체크포인트 — 크래시 복구 규칙의 기준입니다. */
public enum ClaimPhase {
    /** 아직 아무것도 지급 전(또는 지급 시도 중) — 기동 시 QUARANTINE으로 격리. */
    LOCKED,
    /** 인벤 지급·XP·잔여 pending INSERT 완료 — 기동 시 자동 CLAIMED 마감(재지급 없음). */
    PENDING_COMMITTED,
    /** 최종 확정. */
    DONE;

    public static ClaimPhase parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
