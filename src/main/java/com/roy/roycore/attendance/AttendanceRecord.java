package com.roy.roycore.attendance;

import java.time.LocalDate;
import java.util.UUID;

/** Immutable attendance snapshot for one player. Dates are KST (Asia/Seoul). */
public record AttendanceRecord(
        UUID playerUuid,
        String playerName,
        LocalDate lastAttendanceDate,
        int streak,
        int bestStreak,
        int totalDays,
        long balance,
        long updatedAt
) {
    public boolean attendedOn(LocalDate date) {
        return date != null && date.equals(lastAttendanceDate);
    }

    public AttendanceRecord withBalance(long newBalance) {
        return new AttendanceRecord(
                playerUuid,
                playerName,
                lastAttendanceDate,
                streak,
                bestStreak,
                totalDays,
                newBalance,
                updatedAt
        );
    }
}
