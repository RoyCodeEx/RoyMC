package com.roy.roycore.attendance;

import java.time.LocalDate;

/**
 * 출석 달력에서 오늘 보상을 클릭해 수령한 결과.
 *
 * @param status             결과 종류
 * @param today              수령한 날짜(KST)
 * @param cycleStartDate     이번 시즌 1일차 날짜
 * @param cycleNumber        시즌 번호
 * @param dayNum             오늘 일차(1~30)
 * @param streak             수령 후 연속 출석 일수
 * @param bestStreak         수령 후 최고 연속 출석 일수
 * @param totalDays          수령 후 누적 출석 일수
 * @param dailyCoins         지급된 기본 코인
 * @param milestoneCoins     지급된 마일스톤 보너스 코인 (없으면 0)
 * @param milestone          이번 수령으로 달성한 마일스톤 (없으면 null)
 * @param autoConvertedGifts 잔액 자동 교환으로 지급된 선물 수
 * @param balance            수령 후 잔액
 */
public record CalendarClaimResult(
        ClaimStatus status,
        LocalDate today,
        LocalDate cycleStartDate,
        int cycleNumber,
        int dayNum,
        int streak,
        int bestStreak,
        int totalDays,
        long dailyCoins,
        long milestoneCoins,
        MilestoneReward milestone,
        int autoConvertedGifts,
        long balance
) {
    public boolean hasMilestone() {
        return milestone != null;
    }

    public long totalCoins() {
        return dailyCoins + milestoneCoins;
    }
}
