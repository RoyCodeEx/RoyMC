package com.roy.roycore.attendance;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 출석 달력 GUI를 그리는 데 필요한 한 시점의 전체 정보.
 *
 * @param playerId       플레이어 UUID
 * @param playerName     플레이어 이름
 * @param firstJoinDate  개인 첫 접속일(KST). 이 날이 첫 시즌 1일차
 * @param cycleStartDate 현재 시즌 1일차 날짜
 * @param cycleEndDate   현재 시즌 30일차 날짜
 * @param cycleNumber    시즌 번호 (첫 시즌 = 1, 30일마다 +1)
 * @param today          오늘 날짜(KST)
 * @param dayNum         오늘이 이번 시즌 며칠차(1~30)인지
 * @param todayClaimed   오늘 보상을 이미 받았는지
 * @param claimedCount   이번 시즌에서 지금까지 받은 칸 수(1~dayNum)
 * @param missedCount    이번 시즌에서 지금까지 놓친(X) 칸 수(1~dayNum-1)
 * @param streak         연속 출석 일수 (roycore_attendance 기준)
 * @param bestStreak     최고 연속 출석 일수
 * @param totalDays      누적 출석 일수
 * @param balance        출석 코인 잔액
 * @param days           1~30일차 칸 목록 (항상 30개, 순서 = dayNum)
 */
public record CalendarSnapshot(
        UUID playerId,
        String playerName,
        LocalDate firstJoinDate,
        LocalDate cycleStartDate,
        LocalDate cycleEndDate,
        int cycleNumber,
        LocalDate today,
        int dayNum,
        boolean todayClaimed,
        int claimedCount,
        int missedCount,
        int streak,
        int bestStreak,
        int totalDays,
        long balance,
        List<CalendarDay> days
) {
    public CalendarDay day(int dayNum) {
        if (dayNum < 1 || dayNum > days.size()) {
            return null;
        }
        return days.get(dayNum - 1);
    }

    public boolean hasMissedInCycle() {
        return missedCount > 0;
    }
}
