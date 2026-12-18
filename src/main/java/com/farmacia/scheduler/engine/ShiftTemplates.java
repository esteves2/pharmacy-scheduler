package com.farmacia.scheduler.engine;

import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ShiftTemplates {

    private ShiftTemplates() {}

    // ------------------------------------------------------------ weekday shifts (decision 039)
    // Every weekday has two 08-16 openers (slots 0, 1) and two 14-22 closers (slots 4, 5).
    // Everyone else on a full-length day works the midday band, and its layout depends on how
    // many of them there are. The real schedules (Mar 2026 - Feb 2027) only use lunch-break
    // shifts when the day is short: with 6 people in, 87 of 88 days had break shifts; with 7 or
    // more, 10 of 127. Break shifts stretch two people from 9 to 19 so the 18-19 shoulder keeps a
    // third person; with three or more midday people a straight 11-19 does that instead.

    public static final int SLOT_EARLY  = 2;   // starts 09:00
    public static final int SLOT_MIDDLE = 3;   // starts 10:00
    public static final int SLOT_LATE   = 6;   // starts 11:00 or later

    public static final LocalTime[] OPENING = shift(8, 16);
    public static final LocalTime[] CLOSING = shift(14, 22);

    /**
     * Midday shifts for a weekday with {@code mids} full-length people beyond the four anchors,
     * keyed by slot index in fill order. {@code reducedPresent}: someone on reduced hours works
     * 09:00 to early afternoon that day, which covers the morning, so the midday pair shifts later.
     */
    public static LinkedHashMap<Integer, LocalTime[]> middayLayout(int mids, boolean reducedPresent) {
        LinkedHashMap<Integer, LocalTime[]> layout = new LinkedHashMap<>();
        if (mids <= 0) return layout;
        if (mids == 1) {
            layout.put(SLOT_MIDDLE, breakShift(10, 19, 14));
        } else if (mids == 2 && !reducedPresent) {
            layout.put(SLOT_EARLY, breakShift(9, 18, 13));
            layout.put(SLOT_MIDDLE, breakShift(10, 19, 14));
        } else if (mids == 2) {
            layout.put(SLOT_MIDDLE, shift(10, 18));
            layout.put(SLOT_LATE, shift(11, 19));
        } else {
            layout.put(SLOT_EARLY, shift(9, 17));
            layout.put(SLOT_MIDDLE, shift(10, 18));
            layout.put(SLOT_LATE, shift(11, 19));
        }
        return layout;
    }

    /** Midday shifts for anyone beyond the layout (overstaffing), cycled in this order. Decision 017. */
    public static final LocalTime[][] EXTRA_MIDDAY_SHIFTS = {
            shift(12, 20), shift(9, 17), shift(11, 19), shift(10, 18),
    };

    /** Reduced-hours workers start at 09:00 (Sara's 9-15 in the real schedules). Decision 039. */
    public static final LocalTime REDUCED_HOURS_START = LocalTime.of(9, 0);

    /** Which midday slot a shift starting at {@code start} belongs to (for replan's slot owners). */
    public static int middaySlotFor(LocalTime start) {
        if (start.getHour() <= 9) return SLOT_EARLY;
        if (start.getHour() == 10) return SLOT_MIDDLE;
        return SLOT_LATE;
    }

    private static LocalTime[] shift(int startHour, int endHour) {
        return new LocalTime[] { LocalTime.of(startHour, 0), LocalTime.of(endHour, 0), null, null };
    }

    private static LocalTime[] breakShift(int startHour, int endHour, int breakHour) {
        return new LocalTime[] { LocalTime.of(startHour, 0), LocalTime.of(endHour, 0),
                LocalTime.of(breakHour, 0), LocalTime.of(breakHour + 1, 0) };
    }

    // Saturday shifts
    public static final LocalTime SAT_MORNING_START = LocalTime.of(8, 0);
    public static final LocalTime SAT_MORNING_END   = LocalTime.of(15, 0);
    public static final LocalTime SAT_EVENING_START  = LocalTime.of(15, 0);
    public static final LocalTime SAT_EVENING_END    = LocalTime.of(22, 0);

    // Sunday / Holiday shifts
    public static final LocalTime SUN_MORNING_START = LocalTime.of(8, 0);
    public static final LocalTime SUN_MORNING_END   = LocalTime.of(14, 0);
    public static final LocalTime SUN_EVENING_START  = LocalTime.of(14, 0);
    public static final LocalTime SUN_EVENING_END    = LocalTime.of(20, 0);

    // Headcount rules - weekday
    public static final int WEEKDAY_OPEN_HOUR  = 8;
    public static final int WEEKDAY_CLOSE_HOUR = 22;

    // Headcount rules - weekend/holiday
    public static final int WEEKEND_OPEN_HOUR  = 8;
    public static final int WEEKEND_CLOSE_HOUR_SAT = 22;
    public static final int WEEKEND_CLOSE_HOUR_SUN = 20;

    public static final int WEEKEND_TARGET = 2;
    public static final int WEEKEND_MINIMUM = 2;
    public static final int WEEKEND_WORKERS = 4;
    public static final int WEEKEND_PAIRS = 2;
    public static final int REQUIRED_FARMACEUTICAS_PER_PAIR = 1;

    // Weekly-hour thresholds
    // Floor is 37h, not 38h: a weekend week nets 37h (13h weekend pair + 3x8 weekday)
    // and 13 + 8n never lands in 38-40. Accepted by Martim 2026-06-25. See
    // decisions/014-undertime-floor-37h.md and REQUIREMENTS.md.
    public static final int OVERTIME_THRESHOLD_HOURS  = 40;
    public static final int UNDERTIME_THRESHOLD_HOURS = 37;

    // Reduced working hours (decision 036). A worker's weekly target is 40h unless a
    // working-hours period says otherwise; overtime is anything above their own target and
    // the undertime floor sits the same 3h below it as the standard 37h does below 40h.
    public static final int STANDARD_WEEKLY_HOURS = OVERTIME_THRESHOLD_HOURS;

    /** Below this weekly target a worker is kept out of the weekend and holiday rotation. */
    public static final int MIN_WEEKLY_HOURS_FOR_WEEKENDS = 20;

    /**
     * Reduced-hours workers work one weekend in this many weeks, always pair A (Sat morning +
     * Sun afternoon), with Thu-Fri as that week's folgas - Sara's arrangement from January 2027
     * (decision 038).
     */
    public static final int REDUCED_HOURS_WEEKEND_EVERY_WEEKS = 4;

    public static int targetHours(Map<Long, Integer> weeklyTargets, long employeeId) {
        return weeklyTargets.getOrDefault(employeeId, STANDARD_WEEKLY_HOURS);
    }

    public static double undertimeFloor(int targetHours) {
        return targetHours - (STANDARD_WEEKLY_HOURS - UNDERTIME_THRESHOLD_HOURS);
    }
}