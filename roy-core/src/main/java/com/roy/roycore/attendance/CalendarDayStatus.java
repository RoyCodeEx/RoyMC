package com.roy.roycore.attendance;

/**
 * 달력 칸 하나(1~30일차)의 표시 상태.
 *
 * <ul>
 *   <li>{@link #CLAIMED} — 지난 날(오늘 포함) 중 보상을 받은 날 (초록)</li>
 *   <li>{@link #MISSED} — 지난 날 중 보상을 받지 않아 지나간 날 (빨간 X, 클릭 불가)</li>
 *   <li>{@link #TODAY} — 오늘 날짜이며 아직 안 받아서 지금 클릭해 받을 수 있는 날 (금색)</li>
 *   <li>{@link #UPCOMING} — 아직 오지 않은 날 (회색, 클릭 불가)</li>
 * </ul>
 */
public enum CalendarDayStatus {
    CLAIMED,
    MISSED,
    TODAY,
    UPCOMING
}
