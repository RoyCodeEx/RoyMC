package com.roy.roycore.attendance;

/** 출석 달력 오늘 보상 클릭 수령 결과 종류. */
public enum ClaimStatus {
    /** 오늘 보상을 새로 받았습니다. */
    SUCCESS,
    /** 오늘 보상은 이미 받았습니다. (중복 지급 없음) */
    ALREADY_CLAIMED,
    /** DB 오류 등으로 처리하지 못했습니다. (지급 없음) */
    ERROR
}
