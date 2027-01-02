package com.roy.roycore.cozy;

import java.util.UUID;

/**
 * RoyCore 1.8.0 — {@code roycore_cozy_status} 1행(구역당 1개)의 메모리 표현.
 *
 * <p>구역 ID 기본키 · 구역 삭제 시 DB FK({@code ON DELETE CASCADE})로 함께 삭제됩니다.</p>
 */
public final class CozyStatus {
    public final int zoneId;
    public final UUID ownerUuid;
    public final String world;

    /** 침대 앵커(발 위치 기준). 미등록이면 셋 다 null. */
    public Integer anchorX;
    public Integer anchorY;
    public Integer anchorZ;

    public int score;
    /** 0~5 (지붕 미달 시 0 고정). */
    public int tier;
    public boolean hasRoof;
    public long lastScanAt;

    /** 활성 외출 보너스 ID(CozyBoon.id()) — 없으면 null. */
    public String boonType;
    public long boonExpiresAt;
    /** 마지막으로 보너스를 사용한 날의 day_key(05:00 KST 경계). */
    public String boonDayKey;
    public int boonUsesToday;
    /** 취침으로 충전된 '선택 가능' 플래그. */
    public boolean boonReady;

    public CozyDetail detail = CozyDetail.EMPTY;
    public long updatedAt;

    public CozyStatus(int zoneId, UUID ownerUuid, String world) {
        this.zoneId = zoneId;
        this.ownerUuid = ownerUuid;
        this.world = world;
    }

    public boolean hasAnchor() {
        return anchorX != null && anchorY != null && anchorZ != null;
    }

    public void clearAnchor() {
        anchorX = null;
        anchorY = null;
        anchorZ = null;
        score = 0;
        tier = 0;
        hasRoof = false;
        detail = CozyDetail.EMPTY;
    }

    /** 지정 시각 기준 아직 유효한 활성 보너스인지. */
    public boolean isBoonActive(long now) {
        return boonType != null && boonExpiresAt > now;
    }

    /** 지정 시각 기준 남은 보너스 시간(ms). */
    public long boonRemainingMillis(long now) {
        if (!isBoonActive(now)) {
            return 0L;
        }
        return Math.max(0L, boonExpiresAt - now);
    }

    /** dayKey 기준 유효 사용 횟수(날짜가 다르면 0). */
    public int usesOnDay(String dayKey) {
        if (dayKey == null || boonDayKey == null || !dayKey.equals(boonDayKey)) {
            return 0;
        }
        return Math.max(0, boonUsesToday);
    }
}
