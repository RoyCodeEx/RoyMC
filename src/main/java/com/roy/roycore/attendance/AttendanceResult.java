package com.roy.roycore.attendance;

import java.time.LocalDate;

/** Outcome of processing a player's first login on a KST calendar date. */
public record AttendanceResult(
        boolean awarded,
        boolean alreadyAttended,
        LocalDate kstDate,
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
}
