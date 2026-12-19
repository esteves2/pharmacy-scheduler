package com.farmacia.scheduler.engine;

import com.farmacia.scheduler.engine.model.*;
import com.farmacia.scheduler.model.*;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.IsoFields;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression tests for the scheduling engine's invariants. {@link ScheduleEngine#generate}
 * is a pure function (no DB), so we call it directly and assert the rules that must always
 * hold: a pharmacist every open hour, nobody over 40h, at most two lunch breaks per week,
 * hours in the 37-40h band on a normal week, correct holiday handling, and a fair +
 * alternating weekend rotation across many weeks.
 *
 * These also serve as the first automated verification of the weekend-rotation (023) and
 * holiday (024) changes.
 */
class ScheduleEngineTest {

    private static final long PAULA = 1, NIDIA = 2, JESSICA = 3, ANDREIA = 4, CRISTINA = 5,
            NATTY = 6, CAROLINA = 7, CRISANTA = 8, PAULINA = 9;

    private final ScheduleEngine engine = new ScheduleEngine();

    // ---------------------------------------------------------------- scenarios

    @Test
    void normalWeek_allInvariantsHold() {
        WeekResult r = generate(LocalDate.of(2026, 6, 8), Set.of(), List.of(), Map.of(), Map.of());

        assertNoErrors(r);
        assertPharmacistEveryOpenHour(r);
        assertNobodyOverForty(r);
        assertAtMostTwoBreaks(r);

        // Fully-staffed normal week: everyone lands in the 37-40h band.
        r.getWeeklyHoursByEmployee().forEach((id, h) -> assertTrue(h >= 37.0 && h <= 40.0,
                () -> "Employee " + id + " at " + h + "h, expected 37-40 in a normal week"));
    }

    @Test
    void holidayWeek_coverageHolds_folgasKept_holidayIsReducedCrewWithPharmacist() {
        LocalDate monday = LocalDate.of(2026, 3, 30);       // week containing Thu Apr 2 holiday
        LocalDate holiday = LocalDate.of(2026, 4, 2);
        WeekResult r = generate(monday, Set.of(holiday), List.of(), Map.of(), Map.of());

        assertNoErrors(r);
        assertPharmacistEveryOpenHour(r);
        assertNobodyOverForty(r);           // holidays are 6h days — they never cause overtime
        assertAtMostTwoBreaks(r);

        DayPlan hol = day(r, holiday);
        assertEquals(DayType.HOLIDAY, hol.getDayType(), "holiday should use the holiday template");
        assertTrue(hol.farmaceuticasAtHour(9) >= 1, "a pharmacist must staff the holiday");
        assertTrue(hol.getAssignments().size() <= 6,
                () -> "holiday should run a reduced crew, got " + hol.getAssignments().size());

        // Rule 1: a folga never lands on the holiday — nobody is marked off ON the holiday as a
        // "folga" (the holiday itself is the day off). Verified indirectly: no worker exceeds 40h
        // and coverage holds, i.e. the holiday didn't absorb a folga to inflate anyone's week.
    }

    @Test
    void understaffed_degradesGracefullyWithoutCrashingOrOvertime() {
        // Four of the five pharmacists on férias Mon-Fri — a genuine shortage.
        LocalDate monday = LocalDate.of(2026, 6, 8);
        List<EmployeeAbsence> absences = new ArrayList<>();
        for (long id : List.of(NIDIA, JESSICA, ANDREIA, CRISTINA)) {
            absences.add(absence(id, monday, monday.plusDays(4), AbsenceType.FERIAS));
        }
        WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), absences,
                Set.of(), List.of(), Map.of(), Map.of());

        assertNotNull(r, "engine must return a schedule even when short-staffed");
        assertNobodyOverForty(r);           // never push anyone over 40h to cover a shortage
        assertAtMostTwoBreaks(r);
    }

    @Test
    void weekendRotation_isFairAndAlternatesOverManyWeeks() {
        List<ShiftAssignment> history = new ArrayList<>();
        Map<Long, Integer> weekendCount = new HashMap<>();
        Map<Long, List<Character>> patterns = new HashMap<>();

        LocalDate monday = LocalDate.of(2026, 1, 5);        // a Monday
        for (int w = 0; w < 8; w++, monday = monday.plusWeeks(1)) {
            Map<Long, LocalDate> lastWeekend = history.stream()
                    .filter(a -> a.getDate().getDayOfWeek() == DayOfWeek.SATURDAY)
                    .collect(Collectors.toMap(ShiftAssignment::getEmployeeId, ShiftAssignment::getDate,
                            (a, b) -> a.isAfter(b) ? a : b));

            WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), List.of(),
                    Set.of(), new ArrayList<>(history), lastWeekend, Map.of());
            assertNoErrors(r);

            LocalDate saturday = monday.plusDays(5);
            for (SlotAssignment s : day(r, saturday).getAssignments()) {
                weekendCount.merge(s.getEmployeeId(), 1, Integer::sum);
                char pattern = s.getStartTime().getHour() < 12 ? 'A' : 'B';   // Sat morning=A, evening=B
                patterns.computeIfAbsent(s.getEmployeeId(), k -> new ArrayList<>()).add(pattern);
            }
            history.addAll(toHistory(r.getDays()));
        }

        // Fairness: over 8 weekends the load is spread across essentially everyone, F and T
        // alike (no one stuck doing far more than their share).
        int max = weekendCount.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        int min = weekendCount.values().stream().mapToInt(Integer::intValue).min().orElse(0);
        assertTrue(weekendCount.size() >= 8,
                () -> "rotation not spreading — only " + weekendCount.size() + " people worked a weekend");
        assertTrue(max - min <= 3, () -> "weekend load uneven across staff: " + weekendCount);

        // Alternation: anyone who worked 3+ weekends must have used BOTH Sat-morning (A) and
        // Sat-evening (B) — i.e. they were never stuck on one side (the bug 023 fixed).
        patterns.forEach((id, pats) -> {
            if (pats.size() >= 3) {
                assertTrue(pats.contains('A') && pats.contains('B'),
                        () -> "Employee " + id + " never alternated pattern: " + pats);
            }
        });
    }

    @Test
    void replan_midWeek_keepsCoverageAndFolgas_noOvertime() {
        LocalDate monday = LocalDate.of(2026, 6, 8);
        // Generate the full week, treat Mon+Tue as already worked (locked), then replan from
        // Wednesday — as if something changed mid-week. Folgas must still apply so no weekend
        // worker is pushed over 40h on the regenerated days (the gap decision 025 closed).
        WeekResult full = generate(monday, Set.of(), List.of(), Map.of(), Map.of());
        LocalDate wednesday = monday.plusDays(2);
        List<ShiftAssignment> locked = toHistory(full.getDays().stream()
                .filter(d -> d.getDate().isBefore(wednesday))
                .collect(Collectors.toList()));

        WeekResult r = engine.replan(2026, isoWeek(monday), monday, wednesday, staff(), List.of(),
                Set.of(), List.of(), Map.of(), Map.of(), locked);

        assertNobodyOverForty(r);
        assertPharmacistEveryOpenHour(r);
        assertAtMostTwoBreaks(r);
    }

    // ---------------------------------------------------------------- reduced hours (decision 036)

    @Test
    void reducedHours_30hPharmacist_hoursSpreadEvenly_neverAnchors_coverageHolds() {
        LocalDate monday = LocalDate.of(2026, 6, 8);
        Map<Long, Integer> targets = Map.of(NIDIA, 30);
        WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), List.of(),
                Set.of(), List.of(), Map.of(), Map.of(), targets);

        assertNoErrors(r);
        assertPharmacistEveryOpenHour(r);
        assertNobodyOverTarget(r, targets);

        double nidia = r.getWeeklyHoursByEmployee().getOrDefault(NIDIA, 0.0);
        assertTrue(nidia >= 27.0 && nidia <= 30.0, () -> "30h worker got " + nidia + "h");

        for (DayPlan d : r.getDays()) {
            if (d.getDayType() != DayType.WEEKDAY) continue;
            for (SlotAssignment s : d.getAssignments()) {
                if (s.getEmployeeId() != NIDIA) continue;
                assertTrue(s.hoursWorked() <= 6.0,
                        () -> "30h worker should work at most 6h a day, got " + s.hoursWorked() + " on " + d.getDate());
                assertNull(s.getBreakStart(), "reduced shifts have no lunch break");
                assertNotEquals(8, s.getStartTime().getHour(), "reduced worker must not take the 08:00 opening anchor");
                assertNotEquals(22, s.getEndTime().getHour(), "reduced worker must not take the 22:00 closing anchor");
            }
        }
    }

    @Test
    void reducedHours_twoWorkersPlusVacation_coverageAndCapsHold() {
        LocalDate monday = LocalDate.of(2026, 6, 8);
        Map<Long, Integer> targets = Map.of(NIDIA, 30, PAULINA, 24);
        List<EmployeeAbsence> absences = List.of(
                absence(CAROLINA, monday, monday.plusDays(6), AbsenceType.FERIAS));

        WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), absences,
                Set.of(), List.of(), Map.of(), Map.of(), targets);

        assertPharmacistEveryOpenHour(r);
        assertNobodyOverTarget(r, targets);
        assertAtMostTwoBreaks(r);
        assertFalse(r.getDays().stream().anyMatch(d -> d.hasEmployee(CAROLINA)),
                "someone on vacation must not be scheduled");
        double paulina = r.getWeeklyHoursByEmployee().getOrDefault(PAULINA, 0.0);
        assertTrue(paulina >= 21.0 && paulina <= 24.0, () -> "24h worker got " + paulina + "h");
    }

    @Test
    void reducedHours_belowTwentyHours_staysOutOfWeekendRotation() {
        LocalDate monday = LocalDate.of(2026, 6, 8);
        Map<Long, Integer> targets = Map.of(CAROLINA, 16);
        // Everyone else worked last weekend, so Carolina is the longest-waiting — she'd be picked
        // first if she were eligible.
        Map<Long, LocalDate> lastWeekend = new HashMap<>();
        for (Employee e : staff()) {
            if (e.getId() != CAROLINA) lastWeekend.put(e.getId(), monday.minusDays(2));
        }

        WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), List.of(),
                Set.of(), List.of(), lastWeekend, Map.of(), targets);

        assertFalse(day(r, monday.plusDays(5)).hasEmployee(CAROLINA), "16h worker must not work Saturday");
        assertFalse(day(r, monday.plusDays(6)).hasEmployee(CAROLINA), "16h worker must not work Sunday");
        assertNobodyOverTarget(r, targets);
        double carolina = r.getWeeklyHoursByEmployee().getOrDefault(CAROLINA, 0.0);
        assertTrue(carolina >= 13.0 && carolina <= 16.0, () -> "16h worker got " + carolina + "h");
    }

    @Test
    void reducedHours_replanMidWeek_staysWithinTarget() {
        LocalDate monday = LocalDate.of(2026, 6, 8);
        Map<Long, Integer> targets = Map.of(NIDIA, 30);
        WeekResult full = engine.generate(2026, isoWeek(monday), monday, staff(), List.of(),
                Set.of(), List.of(), Map.of(), Map.of(), targets);
        LocalDate wednesday = monday.plusDays(2);
        List<ShiftAssignment> locked = toHistory(full.getDays().stream()
                .filter(d -> d.getDate().isBefore(wednesday))
                .collect(Collectors.toList()));

        WeekResult r = engine.replan(2026, isoWeek(monday), monday, wednesday, staff(), List.of(),
                Set.of(), List.of(), Map.of(), Map.of(), locked, targets);

        assertPharmacistEveryOpenHour(r);
        assertNobodyOverTarget(r, targets);
        double nidia = r.getWeeklyHoursByEmployee().getOrDefault(NIDIA, 0.0);
        assertTrue(nidia >= 27.0 && nidia <= 30.0, () -> "30h worker got " + nidia + "h after replan");
    }

    // ---------------------------------------------------------------- reduced-hours weekends (decision 038)

    @Test
    void reducedHours_weekendWhenDue_isPairA_withThuFriOff_and_665_onMonToWed() {
        LocalDate monday = LocalDate.of(2026, 6, 8);
        LocalDate saturday = monday.plusDays(5);
        Map<Long, Integer> targets = Map.of(NIDIA, 30);
        Map<Long, LocalDate> lastWeekend = new HashMap<>();
        for (Employee e : staff()) lastWeekend.put(e.getId(), saturday.minusWeeks(1));
        lastWeekend.put(NIDIA, saturday.minusWeeks(4));                 // due this weekend

        WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), List.of(),
                Set.of(), List.of(), lastWeekend, Map.of(), targets);

        assertPharmacistEveryOpenHour(r);
        assertNobodyOverTarget(r, targets);
        SlotAssignment sat = shiftOf(r, NIDIA, saturday);
        SlotAssignment sun = shiftOf(r, NIDIA, saturday.plusDays(1));
        assertNotNull(sat, "due reduced-hours worker should work this weekend");
        assertEquals(8, sat.getStartTime().getHour(), "reduced-hours weekends are pair A: Saturday morning");
        assertNotNull(sun);
        assertEquals(14, sun.getStartTime().getHour(), "pair A: Sunday afternoon");
        assertNull(shiftOf(r, NIDIA, monday.plusDays(3)), "Thursday is a folga");
        assertNull(shiftOf(r, NIDIA, monday.plusDays(4)), "Friday is a folga");
        List<Double> monToWed = List.of(0, 1, 2).stream()
                .map(i -> shiftOf(r, NIDIA, monday.plusDays(i)))
                .map(s -> s == null ? 0.0 : s.hoursWorked())
                .toList();
        assertEquals(List.of(6.0, 6.0, 5.0), monToWed, "remaining 17h spread Mon-Wed");
        assertEquals(30.0, r.getWeeklyHoursByEmployee().get(NIDIA), 0.001);
    }

    @Test
    void reducedHours_notDueYet_skipsTheWeekendEvenIfLongestWaiting() {
        LocalDate monday = LocalDate.of(2026, 6, 8);
        LocalDate saturday = monday.plusDays(5);
        Map<Long, Integer> targets = Map.of(NIDIA, 30);
        Map<Long, LocalDate> lastWeekend = new HashMap<>();
        for (Employee e : staff()) lastWeekend.put(e.getId(), saturday.minusWeeks(1));
        lastWeekend.put(NIDIA, saturday.minusWeeks(2));                 // longest-waiting, but not due

        WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), List.of(),
                Set.of(), List.of(), lastWeekend, Map.of(), targets);

        assertNull(shiftOf(r, NIDIA, saturday), "not due — no Saturday");
        assertNull(shiftOf(r, NIDIA, saturday.plusDays(1)), "not due — no Sunday");
        assertEquals(30.0, r.getWeeklyHoursByEmployee().get(NIDIA), 0.001);
        assertPharmacistEveryOpenHour(r);
    }

    @Test
    void reducedHours_overEightWeeks_oneWeekendInFour_alwaysPairA() {
        Map<Long, Integer> targets = Map.of(NIDIA, 30);
        List<ShiftAssignment> history = new ArrayList<>();
        List<Character> nidiaWeekends = new ArrayList<>();

        LocalDate monday = LocalDate.of(2026, 1, 5);
        for (int w = 0; w < 8; w++, monday = monday.plusWeeks(1)) {
            Map<Long, LocalDate> lastWeekend = history.stream()
                    .filter(a -> a.getDate().getDayOfWeek() == DayOfWeek.SATURDAY)
                    .collect(Collectors.toMap(ShiftAssignment::getEmployeeId, ShiftAssignment::getDate,
                            (a, b) -> a.isAfter(b) ? a : b));
            WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), List.of(),
                    Set.of(), new ArrayList<>(history), lastWeekend, Map.of(), targets);
            assertPharmacistEveryOpenHour(r);
            assertNobodyOverTarget(r, targets);

            SlotAssignment sat = shiftOf(r, NIDIA, monday.plusDays(5));
            if (sat != null) nidiaWeekends.add(sat.getStartTime().getHour() < 12 ? 'A' : 'B');
            history.addAll(toHistory(r.getDays()));
        }
        assertEquals(List.of('A', 'A'), nidiaWeekends,
                "30h worker should do exactly 2 weekends in 8 weeks, both pair A");
    }

    // ---------------------------------------------------------------- fixed schedule (decision 040)

    private static final FixedShift JESSICA_10_18 = new FixedShift(LocalDate.of(2026, 1, 1), null,
            LocalTime.of(10, 0), LocalTime.of(18, 0));

    @Test
    void fixedShift_tenToEighteenEveryWeekday_noWeekend_noHoliday() {
        LocalDate monday = LocalDate.of(2026, 6, 8);
        LocalDate holiday = LocalDate.of(2026, 6, 10);
        WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), List.of(),
                Set.of(holiday), List.of(), Map.of(), Map.of(), Map.of(), Map.of(JESSICA, JESSICA_10_18));

        assertNoErrors(r);
        assertPharmacistEveryOpenHour(r);
        assertNobodyOverForty(r);
        assertAtMostTwoBreaks(r);
        for (DayPlan d : r.getDays()) {
            SlotAssignment j = shiftOf(r, JESSICA, d.getDate());
            if (d.getDayType() == DayType.WEEKDAY) {
                assertNotNull(j, () -> "Jessica should work " + d.getDate());
                assertEquals(LocalTime.of(10, 0), j.getStartTime(), () -> "on " + d.getDate());
                assertEquals(LocalTime.of(18, 0), j.getEndTime(), () -> "on " + d.getDate());
            } else {
                assertNull(j, () -> "Jessica works no weekends or holidays, but is on " + d.getDate());
            }
        }
        assertTrue(r.getValidationMessages().stream().noneMatch(m -> m.getMessage().contains("horário fixo")),
                "enough pharmacists: the fixed schedule holds");
    }

    @Test
    void fixedShift_releasedForTheWholeWeek_whenAPharmacistIsAway() {
        // Paula on férias: two of the remaining three pharmacists work the weekend and take
        // their folgas early in the week, leaving one pharmacist for 08:00-22:00 on those days.
        // With Jéssica held at 10-18 the evening or the morning goes uncovered, so she leaves
        // her fixed shift for the week and takes an anchor (Jan 2027: she closed 14-22).
        LocalDate monday = LocalDate.of(2026, 6, 8);
        List<EmployeeAbsence> absences = List.of(
                absence(PAULA, monday, monday.plusDays(6), AbsenceType.FERIAS));
        WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), absences,
                Set.of(), List.of(), Map.of(), Map.of(), Map.of(), Map.of(JESSICA, JESSICA_10_18));

        assertTrue(r.getValidationMessages().stream().anyMatch(m -> m.getMessage().contains("sai do horário fixo")),
                () -> "expected the release message: " + r.getValidationMessages().stream()
                        .map(ValidationMessage::getMessage).toList());
        assertPharmacistEveryOpenHour(r);
        assertNobodyOverForty(r);
        boolean anchor = r.getDays().stream()
                .filter(d -> d.getDayType() == DayType.WEEKDAY)
                .map(d -> shiftOf(r, JESSICA, d.getDate()))
                .filter(Objects::nonNull)
                .anyMatch(s -> s.getStartTime().getHour() == 8 || s.getEndTime().getHour() == 22);
        assertTrue(anchor, "Jessica should take an opening or closing shift this week");
        assertNull(shiftOf(r, JESSICA, monday.plusDays(5)), "still no Saturday");
        assertNull(shiftOf(r, JESSICA, monday.plusDays(6)), "still no Sunday");
    }

    @Test
    void fixedShift_coversTheWeekend_whenNoOtherPharmacistCan() {
        // Paula, Nidia and Andreia away for the weekend: Cristina alone can't put a pharmacist in
        // both pairs, so Jéssica covers (Martim, Dec 2026). Her weekdays stay 10-18 around folgas.
        LocalDate monday = LocalDate.of(2026, 6, 8);
        LocalDate saturday = monday.plusDays(5);
        List<EmployeeAbsence> absences = List.of(
                absence(PAULA, saturday, saturday.plusDays(1), AbsenceType.FERIAS),
                absence(NIDIA, saturday, saturday.plusDays(1), AbsenceType.FERIAS),
                absence(ANDREIA, saturday, saturday.plusDays(1), AbsenceType.FERIAS));
        WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), absences,
                Set.of(), List.of(), Map.of(), Map.of(), Map.of(), Map.of(JESSICA, JESSICA_10_18));

        assertNotNull(shiftOf(r, JESSICA, saturday), "Jessica covers Saturday");
        assertNotNull(shiftOf(r, JESSICA, saturday.plusDays(1)), "Jessica covers Sunday");
        assertPharmacistEveryOpenHour(r);
        assertNobodyOverForty(r);
        assertTrue(r.getValidationMessages().stream().anyMatch(m -> m.getMessage().contains("entra no fim de semana")));
        for (int i = 0; i < 5; i++) {
            SlotAssignment s = shiftOf(r, JESSICA, monday.plusDays(i));
            if (s == null) continue;   // a folga for the weekend
            assertEquals(LocalTime.of(10, 0), s.getStartTime());
            assertEquals(LocalTime.of(18, 0), s.getEndTime());
        }
    }

    @Test
    void fixedShift_fillsIntoTheRotation_ratherThanSomeoneWorkingBackToBackWeekends() {
        // Paula and Nidia worked last weekend; Andreia is off sick this weekend. Only Cristina is a
        // rested pharmacist, so without Jéssica one of Paula/Nidia would work two weekends running.
        LocalDate monday = LocalDate.of(2026, 6, 8);
        LocalDate saturday = monday.plusDays(5);
        Map<Long, LocalDate> lastWeekend = Map.of(PAULA, saturday.minusWeeks(1), NIDIA, saturday.minusWeeks(1));
        List<EmployeeAbsence> absences = List.of(
                absence(ANDREIA, saturday, saturday.plusDays(1), AbsenceType.SICK));
        WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), absences,
                Set.of(), List.of(), lastWeekend, Map.of(), Map.of(), Map.of(JESSICA, JESSICA_10_18));

        assertNotNull(shiftOf(r, JESSICA, saturday), "Jessica fills in on Saturday");
        assertNull(shiftOf(r, PAULA, saturday), "Paula worked last weekend");
        assertNull(shiftOf(r, NIDIA, saturday), "Nidia worked last weekend");
        assertPharmacistEveryOpenHour(r);
    }

    @Test
    void fixedShift_staysOffTheWeekend_whenTheRotationWorksWithoutHer() {
        // Paula and Nidia worked last weekend; Andreia and Cristina are rested and in.
        LocalDate monday = LocalDate.of(2026, 6, 8);
        LocalDate saturday = monday.plusDays(5);
        Map<Long, LocalDate> lastWeekend = Map.of(PAULA, saturday.minusWeeks(1), NIDIA, saturday.minusWeeks(1));
        WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), List.of(),
                Set.of(), List.of(), lastWeekend, Map.of(), Map.of(), Map.of(JESSICA, JESSICA_10_18));

        assertNull(shiftOf(r, JESSICA, saturday), "Jessica stays off");
        assertNull(shiftOf(r, JESSICA, saturday.plusDays(1)), "Jessica stays off");
        assertPharmacistEveryOpenHour(r);
    }

    // ---------------------------------------------------------------- closed holidays (decision 043)

    @Test
    void closedChristmas_onAWeekday_nobodyWorks_andTheDayIsCredited() {
        LocalDate monday = LocalDate.of(2026, 12, 21);
        LocalDate christmas = LocalDate.of(2026, 12, 25);
        WeekResult r = engine.generate(2026, isoWeek(monday), monday, staff(), List.of(),
                Set.of(christmas), List.of(), Map.of(), Map.of(), Map.of(), Map.of(), Set.of(christmas));

        DayPlan day = day(r, christmas);
        assertEquals(DayType.CLOSED, day.getDayType());
        assertTrue(day.getAssignments().isEmpty(), "nobody works a closed holiday");
        assertNoErrors(r);
        assertPharmacistEveryOpenHour(r);
        assertNobodyOverForty(r);
        assertTrue(r.getWarnings().stream().noneMatch(m -> m.getMessage().contains("abaixo")),
                () -> "the closed day counts as paid, so nobody drops below 37h: " + r.getWarnings().stream()
                        .map(ValidationMessage::getMessage).toList());
    }

    @Test
    void closedChristmas_onASaturday_nobodyWorksSaturday_sundayStillStaffed() {
        LocalDate monday = LocalDate.of(2027, 12, 20);
        LocalDate christmas = LocalDate.of(2027, 12, 25);   // a Saturday
        WeekResult r = engine.generate(2027, isoWeek(monday), monday, staff(), List.of(),
                Set.of(christmas), List.of(), Map.of(), Map.of(), Map.of(), Map.of(), Set.of(christmas));

        assertTrue(day(r, christmas).getAssignments().isEmpty(), "nobody works the closed Saturday");
        assertEquals(DayType.CLOSED, day(r, christmas).getDayType());
        assertFalse(day(r, christmas.plusDays(1)).getAssignments().isEmpty(), "Sunday is still staffed");
        assertPharmacistEveryOpenHour(r);
        assertNobodyOverForty(r);
    }

    @Test
    void middayBreaks_onlyOnShortDays() {
        // A normal week of nine: folga days have 7 in, the full day 9 - never a lunch break.
        WeekResult full = generate(LocalDate.of(2026, 6, 8), Set.of(), List.of(), Map.of(), Map.of());
        assertTrue(full.getDays().stream().flatMap(d -> d.getAssignments().stream())
                        .allMatch(s -> s.getBreakStart() == null),
                "with 7+ people every day, nobody takes a lunch break");

        // Two técnicas away: folga days drop to 5 in, and the single midday person gets a break shift.
        LocalDate monday = LocalDate.of(2026, 6, 8);
        List<EmployeeAbsence> absences = List.of(
                absence(NATTY, monday, monday.plusDays(6), AbsenceType.FERIAS),
                absence(CAROLINA, monday, monday.plusDays(6), AbsenceType.FERIAS));
        WeekResult shortWeek = engine.generate(2026, isoWeek(monday), monday, staff(), absences,
                Set.of(), List.of(), Map.of(), Map.of());
        assertTrue(shortWeek.getDays().stream().flatMap(d -> d.getAssignments().stream())
                        .anyMatch(s -> s.getBreakStart() != null),
                "short days use lunch-break shifts to keep the 18-19 shoulder");
        assertAtMostTwoBreaks(shortWeek);
        assertPharmacistEveryOpenHour(shortWeek);
    }

    // ---------------------------------------------------------------- invariant helpers

    private SlotAssignment shiftOf(WeekResult r, long employeeId, LocalDate date) {
        return r.getDays().stream()
                .filter(d -> d.getDate().equals(date))
                .flatMap(d -> d.getAssignments().stream())
                .filter(s -> s.getEmployeeId() == employeeId)
                .findFirst().orElse(null);
    }

    private void assertNobodyOverTarget(WeekResult r, Map<Long, Integer> targets) {
        r.getWeeklyHoursByEmployee().forEach((id, h) -> {
            int target = targets.getOrDefault(id, 40);
            assertTrue(h <= target, () -> "Employee " + id + " over their " + target + "h target: " + h);
        });
    }

    private void assertNoErrors(WeekResult r) {
        assertTrue(r.getErrors().isEmpty(), () -> "unexpected validation ERRORs: "
                + r.getErrors().stream().map(ValidationMessage::getMessage).toList());
    }

    private void assertNobodyOverForty(WeekResult r) {
        r.getWeeklyHoursByEmployee().forEach((id, h) ->
                assertTrue(h <= 40.0, () -> "Employee " + id + " over 40h: " + h));
    }

    private void assertAtMostTwoBreaks(WeekResult r) {
        Map<Long, Integer> breaks = new HashMap<>();
        for (DayPlan d : r.getDays()) {
            for (SlotAssignment s : d.getAssignments()) {
                if (s.getBreakStart() != null) breaks.merge(s.getEmployeeId(), 1, Integer::sum);
            }
        }
        breaks.forEach((id, c) -> assertTrue(c <= 2,
                () -> "Employee " + id + " has " + c + " lunch-break shifts (max 2)"));
    }

    private void assertPharmacistEveryOpenHour(WeekResult r) {
        for (DayPlan d : r.getDays()) {
            if (d.getDayType() == DayType.CLOSED) continue;
            int close = (d.getDayType() == DayType.SUNDAY || d.getDayType() == DayType.HOLIDAY) ? 20 : 22;
            for (int h = 8; h < close; h++) {
                final int hour = h;
                assertTrue(d.farmaceuticasAtHour(h) >= 1, () -> "no pharmacist at " + hour
                        + ":00 on " + d.getDate() + " (" + d.getDayType() + ")");
            }
        }
    }

    // ---------------------------------------------------------------- fixture + plumbing

    private WeekResult generate(LocalDate monday, Set<LocalDate> holidays, List<ShiftAssignment> prior,
                                Map<Long, LocalDate> lastWeekend, Map<Long, LocalDate> lastHoliday) {
        return engine.generate(2026, isoWeek(monday), monday, staff(), List.of(),
                holidays, prior, lastWeekend, lastHoliday);
    }

    private int isoWeek(LocalDate monday) {
        return monday.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    private DayPlan day(WeekResult r, LocalDate date) {
        return r.getDays().stream().filter(d -> d.getDate().equals(date)).findFirst()
                .orElseThrow(() -> new AssertionError("no day plan for " + date));
    }

    /** Turn day plans into ShiftAssignment history rows, as ScheduleService persists them. */
    private List<ShiftAssignment> toHistory(List<DayPlan> days) {
        List<ShiftAssignment> out = new ArrayList<>();
        for (DayPlan d : days) {
            for (SlotAssignment s : d.getAssignments()) {
                ShiftAssignment sa = new ShiftAssignment();
                sa.setEmployeeId(s.getEmployeeId());
                sa.setDate(d.getDate());
                sa.setStartTime(s.getStartTime().toString());
                sa.setEndTime(s.getEndTime().toString());
                sa.setBreakStart(s.getBreakStart() != null ? s.getBreakStart().toString() : null);
                sa.setBreakEnd(s.getBreakEnd() != null ? s.getBreakEnd().toString() : null);
                out.add(sa);
            }
        }
        return out;
    }

    /** The nine active counter staff (Sara is on maternity — modelled by absence, not present here). */
    private List<Employee> staff() {
        return List.of(
                emp(PAULA, "Paula", Role.F), emp(NIDIA, "Nidia", Role.F), emp(JESSICA, "Jessica", Role.F),
                emp(ANDREIA, "Andreia", Role.F), emp(CRISTINA, "Cristina", Role.F),
                emp(NATTY, "Natty", Role.T), emp(CAROLINA, "Carolina", Role.T),
                emp(CRISANTA, "Crisanta", Role.T), emp(PAULINA, "Paulina", Role.T));
    }

    private Employee emp(long id, String name, Role role) {
        Employee e = new Employee();
        e.setId(id);
        e.setName(name);
        e.setRole(role);
        return e;
    }

    private EmployeeAbsence absence(long employeeId, LocalDate start, LocalDate end, AbsenceType type) {
        EmployeeAbsence a = new EmployeeAbsence();
        a.setEmployeeId(employeeId);
        a.setStartDate(start);
        a.setEndDate(end);
        a.setType(type);
        return a;
    }
}
