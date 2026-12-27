package com.roy.roycore.attendance;

import java.time.LocalDate;

/**
 * 출석 달력의 하루 칸 정보.
 *
 * @param dayNum    시즌 1~30일차
 * @param date      그 일차의 실제 날짜(KST)
 * @param status    표시 상태 (수령 완료 / 놓침 / 오늘 받을 수 있음 / 아직 안 온 날)
 * @param claimedAt 수령한 시각(밀리초). 아직 안 받았으면 0
 * @param milestone 이 날이 마일스톤(예: 7일·30일) 보너스가 설정된 날인지
 */
public record CalendarDay(
        int dayNum,
        LocalDate date,
        CalendarDayStatus status,
        long claimedAt,
        boolean milestone
) {
    public boolean claimableToday() {
        return status == CalendarDayStatus.TODAY;
    }
}
