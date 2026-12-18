package com.farmacia.scheduler.engine;

import com.farmacia.scheduler.engine.model.*;
import com.farmacia.scheduler.model.Employee;
import com.farmacia.scheduler.model.Role;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The midday layout depends on how many people are in (decision 039): lunch-break shifts only
 * on short days, straight shifts when there are enough people. A fixed-schedule worker keeps
 * their own shift and takes the closest midday slot (decision 040).
 */
class WeekdayFillerLayoutTest {

    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 6, 10);
    private final WeekdayFiller filler = new WeekdayFiller();

    @Test
    void sixPeople_twoBreakShiftsReachingNineteen() {
        DayPlan day = fill(staff(6), Map.of(), Map.of());

        assertEquals(6, day.getAssignments().size());
        assertEquals(List.of("08-16", "08-16", "09-18 b13", "10-19 b14", "14-22", "14-22"), shifts(day));
        assertTrue(day.headcountAtHour(18) >= 3, "the 18-19 shoulder keeps a third person");
    }

    @Test
    void sevenPeople_noBreaks_nineToSevenTeen_tenToEighteen_elevenToNineteen() {
        DayPlan day = fill(staff(7), Map.of(), Map.of());

        assertTrue(day.getAssignments().stream().allMatch(s -> s.getBreakStart() == null),
                () -> "no lunch breaks with 7 people: " + shifts(day));
        assertEquals(List.of("08-16", "08-16", "09-17", "10-18", "11-19", "14-22", "14-22"), shifts(day));
    }

    @Test
    void ninePeople_extrasAreStraight_startingWithTwelveToTwenty() {
        DayPlan day = fill(staff(9), Map.of(), Map.of());

        assertTrue(day.getAssignments().stream().allMatch(s -> s.getBreakStart() == null));
        assertTrue(shifts(day).contains("12-20"), () -> "expected a 12-20 extra: " + shifts(day));
        assertEquals(9, day.getAssignments().size());
    }

    @Test
    void fivePeople_singleMiddayIsTenToNineteenWithBreak() {
        DayPlan day = fill(staff(5), Map.of(), Map.of());
        assertEquals(List.of("08-16", "08-16", "10-19 b14", "14-22", "14-22"), shifts(day));
    }

    @Test
    void reducedWorkerPresent_startsAtNine_andTheOthersWorkStraight() {
        // 7 in, one of them on 6h: four anchors, the 6h worker 09-15, and two straight midday shifts.
        long reduced = 7;
        DayPlan day = fill(staff(7), Map.of(reduced, 6), Map.of());

        SlotAssignment r = of(day, reduced);
        assertEquals(LocalTime.of(9, 0), r.getStartTime());
        assertEquals(LocalTime.of(15, 0), r.getEndTime());
        assertTrue(day.getAssignments().stream().allMatch(s -> s.getBreakStart() == null),
                () -> "no breaks when a reduced worker covers the morning: " + shifts(day));
        assertTrue(shifts(day).containsAll(List.of("10-18", "11-19")), () -> shifts(day).toString());
    }

    @Test
    void fixedWorker_keepsTenToEighteen_withSevenPeople() {
        long fixed = 3;
        DayPlan day = fill(staff(7), Map.of(), Map.of(fixed, new LocalTime[] { LocalTime.of(10, 0), LocalTime.of(18, 0) }));

        SlotAssignment f = of(day, fixed);
        assertEquals(LocalTime.of(10, 0), f.getStartTime());
        assertEquals(LocalTime.of(18, 0), f.getEndTime());
        assertEquals(List.of("08-16", "08-16", "09-17", "10-18", "11-19", "14-22", "14-22"), shifts(day));
    }

    @Test
    void fixedWorker_onAShortDay_theOtherMiddayKeepsTheEveningShoulder() {
        // 6 in: the layout would be 09-18 and 10-19 with breaks. The fixed 10-18 replaces the
        // 09-18, so the other midday person still covers 18-19.
        long fixed = 3;
        DayPlan day = fill(staff(6), Map.of(), Map.of(fixed, new LocalTime[] { LocalTime.of(10, 0), LocalTime.of(18, 0) }));

        assertEquals(List.of("08-16", "08-16", "10-18", "10-19 b14", "14-22", "14-22"), shifts(day));
        assertTrue(day.headcountAtHour(18) >= 3);
    }

    // ---------------------------------------------------------------- plumbing

    private DayPlan fill(List<Employee> employees, Map<Long, Integer> reduced, Map<Long, LocalTime[]> fixed) {
        return filler.fillWeekday(WEDNESDAY, DayType.WEEKDAY, employees, Set.of(), new WeekAccumulator(),
                new HashMap<>(), Set.of(), Set.of(), new HashMap<>(), new ArrayList<>(),
                Map.of(), reduced, fixed);
    }

    /** n staff, ids 1..n; the first three are pharmacists. */
    private static List<Employee> staff(int n) {
        List<Employee> list = new ArrayList<>();
        for (long id = 1; id <= n; id++) {
            Employee e = new Employee();
            e.setId(id);
            e.setName("E" + id);
            e.setRole(id <= 3 ? Role.F : Role.T);
            list.add(e);
        }
        return list;
    }

    private static SlotAssignment of(DayPlan day, long id) {
        return day.getAssignments().stream().filter(s -> s.getEmployeeId() == id).findFirst()
                .orElseThrow(() -> new AssertionError("employee " + id + " not working"));
    }

    /** Shifts as "HH-HH" (+ " bHH" for a lunch break), sorted. */
    private static List<String> shifts(DayPlan day) {
        return day.getAssignments().stream()
                .map(s -> String.format("%02d-%02d", s.getStartTime().getHour(), s.getEndTime().getHour())
                        + (s.getBreakStart() != null ? " b" + s.getBreakStart().getHour() : ""))
                .sorted()
                .collect(Collectors.toList());
    }
}
