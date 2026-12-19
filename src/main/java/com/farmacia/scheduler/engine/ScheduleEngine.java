package com.farmacia.scheduler.engine;

import com.farmacia.scheduler.engine.model.*;
import com.farmacia.scheduler.model.Employee;
import com.farmacia.scheduler.model.EmployeeAbsence;
import com.farmacia.scheduler.model.Role;
import com.farmacia.scheduler.model.ShiftAssignment;

import com.farmacia.scheduler.model.AbsenceType;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.WeekFields;
import java.util.*;
import java.util.stream.Collectors;

@Component
public class ScheduleEngine {

    private final WeekendAssigner weekendAssigner = new WeekendAssigner();
    private final WeekdayFiller weekdayFiller = new WeekdayFiller();
    private final ShiftTrimmer trimmer = new ShiftTrimmer();
    private final ScheduleValidator validator = new ScheduleValidator();

    public WeekResult generate(
            int isoYear,
            int isoWeek,
            LocalDate monday,
            List<Employee> employees,
            List<EmployeeAbsence> absences,
            Set<LocalDate> holidays,
            List<ShiftAssignment> priorAssignments,
            Map<Long, LocalDate> effectiveLastWeekendWorked,
            Map<Long, LocalDate> lastHolidayWorked) {
        return generate(isoYear, isoWeek, monday, employees, absences, holidays, priorAssignments,
                effectiveLastWeekendWorked, lastHolidayWorked, Map.of());
    }

    /**
     * @param weeklyTargets employee → weekly hours for anyone on a reduced-hours period this week.
     *                      Everyone else works the standard 40h. Decision 036.
     */
    public WeekResult generate(
            int isoYear,
            int isoWeek,
            LocalDate monday,
            List<Employee> employees,
            List<EmployeeAbsence> absences,
            Set<LocalDate> holidays,
            List<ShiftAssignment> priorAssignments,
            Map<Long, LocalDate> effectiveLastWeekendWorked,
            Map<Long, LocalDate> lastHolidayWorked,
            Map<Long, Integer> weeklyTargets) {
        return generate(isoYear, isoWeek, monday, employees, absences, holidays, priorAssignments,
                effectiveLastWeekendWorked, lastHolidayWorked, weeklyTargets, Map.of());
    }

    /**
     * @param fixedShifts employee → fixed weekday shift touching this week (decision 040). Those
     *                    workers keep their shift and never work weekends or holidays. If the week
     *                    then leaves hours without a pharmacist, it is planned again with them
     *                    flexible on weekdays, and that version is kept when it has fewer gaps.
     */
    public WeekResult generate(
            int isoYear,
            int isoWeek,
            LocalDate monday,
            List<Employee> employees,
            List<EmployeeAbsence> absences,
            Set<LocalDate> holidays,
            List<ShiftAssignment> priorAssignments,
            Map<Long, LocalDate> effectiveLastWeekendWorked,
            Map<Long, LocalDate> lastHolidayWorked,
            Map<Long, Integer> weeklyTargets,
            Map<Long, FixedShift> fixedShifts) {
        return generate(isoYear, isoWeek, monday, employees, absences, holidays, priorAssignments,
                effectiveLastWeekendWorked, lastHolidayWorked, weeklyTargets, fixedShifts, Set.of());
    }

    /**
     * @param closedDays holidays (also in {@code holidays}) on which the pharmacy is closed: nobody
     *                   works, and on a weekday everyone is credited a day's hours. Decision 043.
     */
    public WeekResult generate(
            int isoYear,
            int isoWeek,
            LocalDate monday,
            List<Employee> employees,
            List<EmployeeAbsence> absences,
            Set<LocalDate> holidays,
            List<ShiftAssignment> priorAssignments,
            Map<Long, LocalDate> effectiveLastWeekendWorked,
            Map<Long, LocalDate> lastHolidayWorked,
            Map<Long, Integer> weeklyTargets,
            Map<Long, FixedShift> fixedShifts,
            Set<LocalDate> closedDays) {
        WeekResult kept = generateOnce(isoYear, isoWeek, monday, employees, absences, holidays,
                priorAssignments, effectiveLastWeekendWorked, lastHolidayWorked, weeklyTargets,
                fixedShifts, closedDays, false);
        return withFixedFallback(kept, fixedShifts, employees, () -> generateOnce(isoYear, isoWeek, monday,
                employees, absences, holidays, priorAssignments, effectiveLastWeekendWorked,
                lastHolidayWorked, weeklyTargets, fixedShifts, closedDays, true));
    }

    private WeekResult generateOnce(
            int isoYear,
            int isoWeek,
            LocalDate monday,
            List<Employee> employees,
            List<EmployeeAbsence> absences,
            Set<LocalDate> holidays,
            List<ShiftAssignment> priorAssignments,
            Map<Long, LocalDate> effectiveLastWeekendWorked,
            Map<Long, LocalDate> lastHolidayWorked,
            Map<Long, Integer> weeklyTargets,
            Map<Long, FixedShift> fixedShifts,
            Set<LocalDate> closedDays,
            boolean releaseFixed) {

        List<Employee> rotationPool = rotationPool(employees, weeklyTargets);
        WeekAccumulator accumulator = new WeekAccumulator();
        seedPriorWeeks(accumulator, priorAssignments);

        Set<Long> hadBreakShiftLastWeek = computeHadBreakShiftLastWeek(priorAssignments, monday);
        Map<Long, Boolean> lastWeekendPattern = computeLastWeekendPattern(priorAssignments);
        Map<Integer, Long> slotOwnerForWeek = new HashMap<>();
        Map<Long, Integer> breaksThisWeek = new HashMap<>();

        List<ValidationMessage> messages = new ArrayList<>();
        List<DayPlan> days = new ArrayList<>();

        LocalDate saturday = monday.plusDays(5);
        LocalDate sunday = monday.plusDays(6);

        // Phase 1a: Weekend
        Set<Long> absentSat = absentEmployeesOn(absences, saturday);
        Set<Long> absentSun = absentEmployeesOn(absences, sunday);
        Set<Long> reducedIds = reducedHoursWeekendWorkers(employees, weeklyTargets);
        List<DayPlan> weekendDays = closeDays(closedDays, accumulator, weekendAssigner.assignWeekend(
                saturday, sunday, weekendCandidates(rotationPool, reducedIds, effectiveLastWeekendWorked, saturday, fixedShifts, absentSat, absentSun),
                holidays, absentSat, absentSun, accumulator, messages,
                effectiveLastWeekendWorked, lastWeekendPattern, reducedIds));
        noteFixedWeekendCover(weekendDays, fixedShifts, saturday, employees, messages);

        // Holidays rotate on their OWN scoreboard, independent of weekends (decision 024):
        // the feriado crew is whoever has gone longest without working a holiday. Working a
        // weekend never affects this, and working a holiday never affects the weekend sort.
        Map<Long, LocalDate> holidayRotation = new HashMap<>(lastHolidayWorked);

        // Phase 1c: Programmatic weekday folgas for everyone who worked the weekend.
        // No contract tiers — every weekend worker gets 2 compensating weekday folgas,
        // landing them at ~37h. See decisions/016.
        Set<Long> weekendWorkerIds = weekendDays.stream()
                .flatMap(d -> d.getAssignments().stream())
                .map(SlotAssignment::getEmployeeId)
                .collect(Collectors.toSet());
        List<Employee> folgaWorkers = employees.stream()
                .filter(emp -> weekendWorkerIds.contains(emp.getId()))
                .sorted(Comparator.comparingLong(Employee::getId))
                .toList();
        Map<LocalDate, Set<Long>> programmaticFolgas = computeFolgaDays(folgaWorkers, monday, holidays, reducedIds);

        // Phase 1b: Mid-week holidays (Mon-Fri only)
        Map<LocalDate, DayPlan> holidayPlans = new HashMap<>();
        for (LocalDate date = monday; !date.isAfter(monday.plusDays(4)); date = date.plusDays(1)) {
            if (closedDays.contains(date)) {
                holidayPlans.put(date, new DayPlan(date, DayType.CLOSED));
            } else if (holidays.contains(date)) {
                Set<Long> absent = absentEmployeesOn(absences, date);
                DayPlan plan = weekendAssigner.assignHoliday(
                        date, withoutFixed(rotationPool, fixedShifts, date), absent, accumulator, messages, holidayRotation);
                LocalDate worked = date;
                plan.getAssignments().forEach(slot -> holidayRotation.put(slot.getEmployeeId(), worked));
                holidayPlans.put(date, plan);
            }
        }

        // Phase 1d: reduced-hours workers — spread what's left of their weekly target (after any
        // weekend/holiday shifts) over the weekdays they're available. Decision 036.
        Map<Long, Map<LocalDate, Integer>> reducedPlan = planReducedHours(
                employees, weeklyTargets, monday, holidays, absences, programmaticFolgas, accumulator);

        // Phase 2: Weekday fill (skip mid-week holidays — already assigned)
        for (LocalDate date = monday; !date.isAfter(monday.plusDays(5)); date = date.plusDays(1)) {
            if (date.equals(saturday)) continue;
            if (holidayPlans.containsKey(date)) {
                days.add(holidayPlans.get(date));
                continue;
            }

            Set<Long> absent = new HashSet<>(absentEmployeesOn(absences, date));
            absent.addAll(programmaticFolgas.getOrDefault(date, Set.of()));
            Map<Long, Integer> reducedToday = reducedHoursOn(reducedPlan, date, absent);
            DayType dayType = date.getDayOfWeek() == DayOfWeek.SATURDAY ? DayType.SATURDAY : DayType.WEEKDAY;
            DayPlan plan = weekdayFiller.fillWeekday(
                    date, dayType, employees, absent, accumulator,
                    slotOwnerForWeek, hadBreakShiftLastWeek, weekendWorkerIds, breaksThisWeek, messages,
                    weeklyTargets, reducedToday, releaseFixed ? Map.of() : fixedOn(fixedShifts, date));
            days.add(plan);
        }

        days.addAll(weekendDays);
        days.sort(Comparator.comparing(DayPlan::getDate));

        Map<Long, String> idToName = employees.stream()
                .collect(Collectors.toMap(Employee::getId, Employee::getName));

        // Phase 3: Trim overtime (each person against their own weekly target)
        trimmer.trim(days, accumulator, messages, idToName, weeklyTargets);

        // Phase 4: Validate
        LocalDate weekEnd = monday.plusDays(6);
        Map<Long, Double> absenceCredits = withClosedDayCredits(
                computeAbsenceCredits(absences, monday, weekEnd, weeklyTargets), employees, closedDays, monday, weekEnd, weeklyTargets);
        List<ValidationMessage> validationMessages =
                validator.validate(days, accumulator, idToName, absenceCredits, weeklyTargets);
        messages.addAll(validationMessages);

        return new WeekResult(isoYear, isoWeek, days, messages, accumulator.getAllWeeklyHours());
    }

    public WeekResult replan(
            int isoYear, int isoWeek, LocalDate monday, LocalDate today,
            List<Employee> employees, List<EmployeeAbsence> absences,
            Set<LocalDate> holidays, List<ShiftAssignment> priorAssignments,
            Map<Long, LocalDate> effectiveLastWeekendWorked,
            Map<Long, LocalDate> lastHolidayWorked,
            List<ShiftAssignment> lockedAssignments) {
        return replan(isoYear, isoWeek, monday, today, employees, absences, holidays, priorAssignments,
                effectiveLastWeekendWorked, lastHolidayWorked, lockedAssignments, Map.of());
    }

    public WeekResult replan(
            int isoYear, int isoWeek, LocalDate monday, LocalDate today,
            List<Employee> employees, List<EmployeeAbsence> absences,
            Set<LocalDate> holidays, List<ShiftAssignment> priorAssignments,
            Map<Long, LocalDate> effectiveLastWeekendWorked,
            Map<Long, LocalDate> lastHolidayWorked,
            List<ShiftAssignment> lockedAssignments,
            Map<Long, Integer> weeklyTargets) {
        return replan(isoYear, isoWeek, monday, today, employees, absences, holidays, priorAssignments,
                effectiveLastWeekendWorked, lastHolidayWorked, lockedAssignments, weeklyTargets, Map.of());
    }

    /** Replan with fixed weekday shifts; same fallback as {@link #generate}. Decision 040. */
    public WeekResult replan(
            int isoYear, int isoWeek, LocalDate monday, LocalDate today,
            List<Employee> employees, List<EmployeeAbsence> absences,
            Set<LocalDate> holidays, List<ShiftAssignment> priorAssignments,
            Map<Long, LocalDate> effectiveLastWeekendWorked,
            Map<Long, LocalDate> lastHolidayWorked,
            List<ShiftAssignment> lockedAssignments,
            Map<Long, Integer> weeklyTargets,
            Map<Long, FixedShift> fixedShifts) {
        return replan(isoYear, isoWeek, monday, today, employees, absences, holidays, priorAssignments,
                effectiveLastWeekendWorked, lastHolidayWorked, lockedAssignments, weeklyTargets, fixedShifts, Set.of());
    }

    /** Replan with closed holidays; see {@link #generate} (decision 043). */
    public WeekResult replan(
            int isoYear, int isoWeek, LocalDate monday, LocalDate today,
            List<Employee> employees, List<EmployeeAbsence> absences,
            Set<LocalDate> holidays, List<ShiftAssignment> priorAssignments,
            Map<Long, LocalDate> effectiveLastWeekendWorked,
            Map<Long, LocalDate> lastHolidayWorked,
            List<ShiftAssignment> lockedAssignments,
            Map<Long, Integer> weeklyTargets,
            Map<Long, FixedShift> fixedShifts,
            Set<LocalDate> closedDays) {
        WeekResult kept = replanOnce(isoYear, isoWeek, monday, today, employees, absences, holidays,
                priorAssignments, effectiveLastWeekendWorked, lastHolidayWorked, lockedAssignments,
                weeklyTargets, fixedShifts, closedDays, false);
        return withFixedFallback(kept, fixedShifts, employees, () -> replanOnce(isoYear, isoWeek, monday, today,
                employees, absences, holidays, priorAssignments, effectiveLastWeekendWorked,
                lastHolidayWorked, lockedAssignments, weeklyTargets, fixedShifts, closedDays, true));
    }

    private WeekResult replanOnce(
            int isoYear, int isoWeek, LocalDate monday, LocalDate today,
            List<Employee> employees, List<EmployeeAbsence> absences,
            Set<LocalDate> holidays, List<ShiftAssignment> priorAssignments,
            Map<Long, LocalDate> effectiveLastWeekendWorked,
            Map<Long, LocalDate> lastHolidayWorked,
            List<ShiftAssignment> lockedAssignments,
            Map<Long, Integer> weeklyTargets,
            Map<Long, FixedShift> fixedShifts,
            Set<LocalDate> closedDays,
            boolean releaseFixed) {

        List<Employee> rotationPool = rotationPool(employees, weeklyTargets);
        Set<Long> reducedIds = reducedHoursWeekendWorkers(employees, weeklyTargets);
        LocalDate saturday = monday.plusDays(5);
        LocalDate sunday = monday.plusDays(6);

        WeekAccumulator accumulator = new WeekAccumulator();
        seedPriorWeeks(accumulator, priorAssignments);
        for (ShiftAssignment sa : lockedAssignments) {
            accumulator.addHours(sa.getEmployeeId(), computeHours(sa));
        }

        Set<Long> hadBreakShiftLastWeek = computeHadBreakShiftLastWeek(priorAssignments, monday);
        Map<Long, Boolean> lastWeekendPattern = computeLastWeekendPattern(priorAssignments);
        // Seed slot owners from locked weekday assignments (past days of this week)
        Set<Long> notSlotOwners = new HashSet<>(fixedShifts.keySet());
        weeklyTargets.forEach((id, target) -> {
            if (target < ShiftTemplates.STANDARD_WEEKLY_HOURS) notSlotOwners.add(id);
        });
        Map<Integer, Long> slotOwnerForWeek = seedSlotOwners(lockedAssignments, notSlotOwners);
        Map<Long, Integer> breaksThisWeek = new HashMap<>();
        // Count lunch breaks already used in the locked (past) days, so the weekly cap of 2
        // spans the whole week — not just the regenerated part. (Decision 025.)
        for (ShiftAssignment sa : lockedAssignments) {
            if (sa.getBreakStart() != null) breaksThisWeek.merge(sa.getEmployeeId(), 1, Integer::sum);
        }

        List<ValidationMessage> messages = new ArrayList<>();

        Map<Long, Employee> employeeMap = employees.stream()
                .collect(Collectors.toMap(Employee::getId, e -> e));

        Map<LocalDate, DayPlan> daysByDate = new TreeMap<>();
        for (ShiftAssignment sa : lockedAssignments) {
            LocalDate date = sa.getDate();
            DayPlan plan = daysByDate.computeIfAbsent(date, d -> new DayPlan(d, dayTypeOf(d, holidays)));
            Employee emp = employeeMap.get(sa.getEmployeeId());
            plan.addAssignment(new SlotAssignment(
                    sa.getEmployeeId(),
                    emp != null ? emp.getName() : "Unknown",
                    emp != null ? emp.getRole() : null,
                    date,
                    LocalTime.parse(sa.getStartTime()),
                    LocalTime.parse(sa.getEndTime()),
                    sa.getBreakStart() != null ? LocalTime.parse(sa.getBreakStart()) : null,
                    sa.getBreakEnd() != null ? LocalTime.parse(sa.getBreakEnd()) : null));
        }

        Map<Long, LocalDate> phase1bRotation = new HashMap<>(effectiveLastWeekendWorked);

        // Phase 1a: weekend — only if Saturday is still in the future
        if (!today.isAfter(saturday)) {
            Set<Long> absentSat = absentEmployeesOn(absences, saturday);
            Set<Long> absentSun = absentEmployeesOn(absences, sunday);
            List<DayPlan> weekendDays = closeDays(closedDays, accumulator, weekendAssigner.assignWeekend(
                    saturday, sunday, weekendCandidates(rotationPool, reducedIds, effectiveLastWeekendWorked, saturday, fixedShifts, absentSat, absentSun),
                    holidays, absentSat, absentSun, accumulator, messages,
                    effectiveLastWeekendWorked, lastWeekendPattern, reducedIds));
            noteFixedWeekendCover(weekendDays, fixedShifts, saturday, employees, messages);
            weekendDays.forEach(d -> daysByDate.put(d.getDate(), d));
            weekendDays.stream()
                    .filter(d -> d.getDate().equals(saturday))
                    .findFirst()
                    .ifPresent(satPlan -> satPlan.getAssignments()
                            .forEach(slot -> phase1bRotation.put(slot.getEmployeeId(), saturday)));
        } else if (today.equals(sunday)) {
            lockedAssignments.stream()
                    .filter(sa -> sa.getDate().equals(saturday))
                    .forEach(sa -> phase1bRotation.put(sa.getEmployeeId(), saturday));
            Set<Long> absentSun = absentEmployeesOn(absences, sunday);
            DayPlan sunPlan = closedDays.contains(sunday) ? new DayPlan(sunday, DayType.CLOSED)
                    : weekendAssigner.assignHoliday(
                    sunday, withoutFixed(rotationPool, fixedShifts, sunday), absentSun, accumulator, messages, phase1bRotation);
            daysByDate.put(sunday, sunPlan);
        }

        // Phase 1b: mid-week holidays from today (Mon–Fri only). Holidays use their own
        // rotation scoreboard, independent of weekends (decision 024). (The standalone-Sunday
        // regen above stays on the weekend rotation, since it's a weekend day, not a feriado.)
        Map<Long, LocalDate> holidayRotation = new HashMap<>(lastHolidayWorked);
        LocalDate fillFrom = today.isBefore(monday) ? monday : today;
        for (LocalDate date = fillFrom; !date.isAfter(monday.plusDays(4)); date = date.plusDays(1)) {
            if (!daysByDate.containsKey(date) && closedDays.contains(date)) {
                daysByDate.put(date, new DayPlan(date, DayType.CLOSED));
            } else if (!daysByDate.containsKey(date) && holidays.contains(date)) {
                Set<Long> absent = absentEmployeesOn(absences, date);
                DayPlan plan = weekendAssigner.assignHoliday(
                        date, withoutFixed(rotationPool, fixedShifts, date), absent, accumulator, messages, holidayRotation);
                LocalDate worked = date;
                plan.getAssignments().forEach(slot -> holidayRotation.put(slot.getEmployeeId(), worked));
                daysByDate.put(date, plan);
            }
        }

        // Programmatic folgas for the weekend workers, applied to the regenerated (future)
        // days. The crew is whoever ended up on Sat/Sun — the locked past crew or a newly
        // assigned one. Folgas that fall on locked past days are already reflected there;
        // Phase 2 only processes future days, so only the future folgas are applied. (Decision 025.)
        Set<Long> weekendWorkerIds = daysByDate.entrySet().stream()
                .filter(e -> e.getKey().equals(saturday) || e.getKey().equals(sunday))
                .flatMap(e -> e.getValue().getAssignments().stream())
                .map(SlotAssignment::getEmployeeId)
                .collect(Collectors.toSet());
        List<Employee> folgaWorkers = employees.stream()
                .filter(emp -> weekendWorkerIds.contains(emp.getId()))
                .sorted(Comparator.comparingLong(Employee::getId))
                .toList();
        Map<LocalDate, Set<Long>> programmaticFolgas = computeFolgaDays(folgaWorkers, monday, holidays, reducedIds);

        // Reduced-hours workers: spread what's left of their target (after the locked days and
        // any weekend/holiday shifts) over the remaining weekdays. Decision 036.
        Map<Long, Map<LocalDate, Integer>> reducedPlan = planReducedHours(
                employees, weeklyTargets, fillFrom, holidays, absences, programmaticFolgas, accumulator);

        // Phase 2: normal weekdays from today (Mon–Sat, not already assigned, not holidays)
        for (LocalDate date = fillFrom; !date.isAfter(saturday); date = date.plusDays(1)) {
            if (daysByDate.containsKey(date)) continue;
            if (holidays.contains(date)) continue;
            DayType dayType = date.getDayOfWeek() == DayOfWeek.SATURDAY ? DayType.SATURDAY : DayType.WEEKDAY;
            Set<Long> absent = new HashSet<>(absentEmployeesOn(absences, date));
            absent.addAll(programmaticFolgas.getOrDefault(date, Set.of()));
            Map<Long, Integer> reducedToday = reducedHoursOn(reducedPlan, date, absent);
            DayPlan plan = weekdayFiller.fillWeekday(
                    date, dayType, employees, absent, accumulator,
                    slotOwnerForWeek, hadBreakShiftLastWeek, weekendWorkerIds, breaksThisWeek, messages,
                    weeklyTargets, reducedToday, releaseFixed ? Map.of() : fixedOn(fixedShifts, date));
            daysByDate.put(date, plan);
        }

        List<DayPlan> allDays = new ArrayList<>(daysByDate.values());
        List<DayPlan> newDays = allDays.stream()
                .filter(d -> !d.getDate().isBefore(fillFrom))
                .toList();

        Map<Long, String> idToName = employees.stream()
                .collect(Collectors.toMap(Employee::getId, Employee::getName));

        trimmer.trim(newDays, accumulator, messages, idToName, weeklyTargets);

        Map<Long, Double> absenceCredits = withClosedDayCredits(
                computeAbsenceCredits(absences, monday, sunday, weeklyTargets), employees, closedDays, monday, sunday, weeklyTargets);
        messages.addAll(validator.validate(allDays, accumulator, idToName, absenceCredits, weeklyTargets));

        return new WeekResult(isoYear, isoWeek, allDays, messages, accumulator.getAllWeeklyHours());
    }

    /** Last Saturday each employee worked: was it the morning (Pair A) side? Drives A<->B alternation. */
    private Map<Long, Boolean> computeLastWeekendPattern(List<ShiftAssignment> prior) {
        Map<Long, ShiftAssignment> lastSat = new HashMap<>();
        for (ShiftAssignment a : prior) {
            if (a.getDate().getDayOfWeek() != DayOfWeek.SATURDAY) continue;
            ShiftAssignment cur = lastSat.get(a.getEmployeeId());
            if (cur == null || a.getDate().isAfter(cur.getDate())) {
                lastSat.put(a.getEmployeeId(), a);
            }
        }
        Map<Long, Boolean> wasPairA = new HashMap<>();
        lastSat.forEach((id, a) ->
                wasPairA.put(id, LocalTime.parse(a.getStartTime()).getHour() < 12));
        return wasPairA;
    }

    private Set<Long> computeHadBreakShiftLastWeek(List<ShiftAssignment> priorAssignments, LocalDate monday) {
        LocalDate lastMonday = monday.minusWeeks(1);
        LocalDate lastSunday = monday.minusDays(1);
        return priorAssignments.stream()
                .filter(sa -> !sa.getDate().isBefore(lastMonday) && !sa.getDate().isAfter(lastSunday))
                .filter(sa -> sa.getBreakStart() != null)
                .map(ShiftAssignment::getEmployeeId)
                .collect(Collectors.toSet());
    }

    /**
     * Seeds the slot-owner map from locked weekday assignments (used during replan): 08-16 claims
     * opening slot 0 then 1, 14-22 closing slot 4 then 5, anything else the midday slot for its
     * start time. Reduced-hours and fixed-schedule workers are placed outside the slots, so they
     * never own one.
     */
    private Map<Integer, Long> seedSlotOwners(List<ShiftAssignment> lockedAssignments, Set<Long> skip) {
        Map<Integer, Long> owners = new HashMap<>();
        for (ShiftAssignment sa : lockedAssignments) {
            DayOfWeek dow = sa.getDate().getDayOfWeek();
            if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) continue;
            if (skip.contains(sa.getEmployeeId())) continue;
            if (owners.containsValue(sa.getEmployeeId())) continue; // employee already owns a slot

            LocalTime start = LocalTime.parse(sa.getStartTime());
            LocalTime end   = LocalTime.parse(sa.getEndTime());
            int[] candidates;
            if (start.equals(ShiftTemplates.OPENING[0]) && end.equals(ShiftTemplates.OPENING[1])) {
                candidates = new int[] { 0, 1 };
            } else if (start.equals(ShiftTemplates.CLOSING[0]) && end.equals(ShiftTemplates.CLOSING[1])) {
                candidates = new int[] { 4, 5 };
            } else {
                candidates = new int[] { ShiftTemplates.middaySlotFor(start) };
            }
            for (int i : candidates) {
                if (!owners.containsKey(i)) {
                    owners.put(i, sa.getEmployeeId());
                    break;
                }
            }
        }
        return owners;
    }

    // ---------------------------------------------------------------- fixed schedules (decision 040)

    /**
     * Weekend candidates. Fixed-schedule workers are left out unless the others can't staff the
     * weekend without someone working two weekends in a row: fewer than four people, or fewer than
     * one pharmacist per pair, who are in both days and didn't work last weekend. Then the fixed
     * workers join the pool and, having waited longest, fill the gap. Martim (Dec 2026): Jéssica
     * stays off weekends but fills into the rotation when the numbers don't allow it as wanted -
     * Sara's maternity leave, someone off sick. Decision 040.
     */
    private static List<Employee> weekendCandidates(List<Employee> rotationPool, Set<Long> reducedIds,
                                                    Map<Long, LocalDate> lastWeekendWorked, LocalDate saturday,
                                                    Map<Long, FixedShift> fixedShifts,
                                                    Set<Long> absentSat, Set<Long> absentSun) {
        List<Employee> withoutFixed = weekendPool(withoutFixed(rotationPool, fixedShifts, saturday),
                reducedIds, lastWeekendWorked, saturday);
        if (withoutFixed.size() == rotationPool.size()) return withoutFixed;
        LocalDate lastSaturday = saturday.minusWeeks(1);
        List<Employee> rested = withoutFixed.stream()
                .filter(e -> !absentSat.contains(e.getId()) && !absentSun.contains(e.getId()))
                .filter(e -> lastWeekendWorked.getOrDefault(e.getId(), LocalDate.MIN).isBefore(lastSaturday))
                .toList();
        long restedPharmacists = rested.stream().filter(e -> e.getRole() == Role.F).count();
        boolean enough = rested.size() >= ShiftTemplates.WEEKEND_WORKERS
                && restedPharmacists >= (long) ShiftTemplates.WEEKEND_PAIRS * ShiftTemplates.REQUIRED_FARMACEUTICAS_PER_PAIR;
        return enough ? withoutFixed : weekendPool(rotationPool, reducedIds, lastWeekendWorked, saturday);
    }

    /** INFO when a fixed-schedule worker ended up covering the weekend. */
    private static void noteFixedWeekendCover(List<DayPlan> weekendDays, Map<Long, FixedShift> fixedShifts,
                                              LocalDate saturday, List<Employee> employees,
                                              List<ValidationMessage> messages) {
        Set<Long> working = weekendDays.stream()
                .flatMap(d -> d.getAssignments().stream())
                .map(SlotAssignment::getEmployeeId)
                .collect(Collectors.toSet());
        employees.stream()
                .filter(e -> working.contains(e.getId()))
                .filter(e -> fixedShifts.containsKey(e.getId()) && fixedShifts.get(e.getId()).coversDate(saturday))
                .forEach(e -> messages.add(ValidationMessage.info(saturday, null,
                        e.getName() + " entra no fim de semana: sem ela, alguém faria dois fins de semana seguidos")));
    }

    /** The pool without anyone whose fixed schedule covers {@code date}: no weekends, no holidays. */
    private static List<Employee> withoutFixed(List<Employee> pool, Map<Long, FixedShift> fixedShifts, LocalDate date) {
        if (fixedShifts.isEmpty()) return pool;
        return pool.stream()
                .filter(e -> {
                    FixedShift f = fixedShifts.get(e.getId());
                    return f == null || !f.coversDate(date);
                })
                .toList();
    }

    /** Fixed shifts that apply on a weekday: employee → {start, end}. */
    private static Map<Long, LocalTime[]> fixedOn(Map<Long, FixedShift> fixedShifts, LocalDate date) {
        Map<Long, LocalTime[]> today = new HashMap<>();
        fixedShifts.forEach((id, f) -> {
            if (f.appliesOn(date)) today.put(id, new LocalTime[] { f.start(), f.end() });
        });
        return today;
    }

    /**
     * Keeps the week planned around fixed schedules unless it leaves hours without a pharmacist.
     * Then the week is planned again with the fixed workers flexible on weekdays (still no weekends
     * or holidays), and that version wins if it has fewer uncovered hours. The real schedules do the
     * same: in the week of 25 Jan 2027, with a pharmacist on holiday, Jéssica left her 10-18 and
     * closed 14-22 for the whole week.
     */
    private WeekResult withFixedFallback(WeekResult kept, Map<Long, FixedShift> fixedShifts,
                                         List<Employee> employees,
                                         java.util.function.Supplier<WeekResult> released) {
        if (fixedShifts.isEmpty()) return kept;
        int gaps = pharmacistGapHours(kept);
        if (gaps == 0) return kept;
        WeekResult alternative = released.get();
        if (pharmacistGapHours(alternative) >= gaps) return kept;
        String names = employees.stream()
                .filter(e -> fixedShifts.containsKey(e.getId()))
                .map(Employee::getName)
                .sorted()
                .collect(Collectors.joining(", "));
        List<ValidationMessage> messages = new ArrayList<>(alternative.getValidationMessages());
        messages.add(0, ValidationMessage.info(null, null,
                names + " sai do horário fixo esta semana: sem isso faltaria farmacêutica em "
                        + gaps + "h"));
        return new WeekResult(alternative.getIsoYear(), alternative.getIsoWeek(), alternative.getDays(),
                messages, alternative.getWeeklyHoursByEmployee());
    }

    /** Open hours, across the week, with no pharmacist on duty. */
    private static int pharmacistGapHours(WeekResult result) {
        int gaps = 0;
        for (DayPlan day : result.getDays()) {
            if (day.getDayType() == DayType.CLOSED) continue;
            int close = (day.getDayType() == DayType.SUNDAY || day.getDayType() == DayType.HOLIDAY) ? 20 : 22;
            for (int hour = 8; hour < close; hour++) {
                if (day.farmaceuticasAtHour(hour) == 0) gaps++;
            }
        }
        return gaps;
    }

    private static DayType dayTypeOf(LocalDate date, Set<LocalDate> holidays) {
        if (holidays.contains(date)) return DayType.HOLIDAY;
        return switch (date.getDayOfWeek()) {
            case SATURDAY -> DayType.SATURDAY;
            case SUNDAY -> DayType.SUNDAY;
            default -> DayType.WEEKDAY;
        };
    }

    private void seedPriorWeeks(WeekAccumulator accumulator, List<ShiftAssignment> priorAssignments) {
        if (priorAssignments.isEmpty()) return;

        WeekFields iso = WeekFields.ISO;
        long distinctWeeks = priorAssignments.stream()
                .map(a -> a.getDate().get(iso.weekOfWeekBasedYear()) * 10000
                        + a.getDate().get(iso.weekBasedYear()))
                .distinct()
                .count();

        Map<Long, Double> hoursByEmployee = new HashMap<>();
        for (ShiftAssignment assignment : priorAssignments) {
            double hours = computeHours(assignment);
            hoursByEmployee.merge(assignment.getEmployeeId(), hours, Double::sum);
        }

        for (Map.Entry<Long, Double> entry : hoursByEmployee.entrySet()) {
            accumulator.seedPriorWeeksHours(entry.getKey(), entry.getValue() / distinctWeeks);
        }
    }

    private double computeHours(ShiftAssignment assignment) {
        LocalTime start = LocalTime.parse(assignment.getStartTime());
        LocalTime end   = LocalTime.parse(assignment.getEndTime());
        long minutes = java.time.Duration.between(start, end).toMinutes();
        if (assignment.getBreakStart() != null && assignment.getBreakEnd() != null) {
            LocalTime bStart = LocalTime.parse(assignment.getBreakStart());
            LocalTime bEnd   = LocalTime.parse(assignment.getBreakEnd());
            minutes -= java.time.Duration.between(bStart, bEnd).toMinutes();
        }
        return minutes / 60.0;
    }

    // ---------------------------------------------------------------- closed holidays (decision 043)

    /** Weekend days that are closed holidays lose their crew (and its hours): nobody works. */
    private static List<DayPlan> closeDays(Set<LocalDate> closedDays, WeekAccumulator accumulator, List<DayPlan> days) {
        if (closedDays.isEmpty()) return days;
        List<DayPlan> result = new ArrayList<>();
        for (DayPlan day : days) {
            if (!closedDays.contains(day.getDate())) { result.add(day); continue; }
            day.getAssignments().forEach(a -> accumulator.removeHours(a.getEmployeeId(), a.hoursWorked()));
            result.add(new DayPlan(day.getDate(), DayType.CLOSED));
        }
        return result;
    }

    /** A closed weekday counts as a paid day for everyone: a fifth of their weekly target. */
    public static Map<Long, Double> withClosedDayCredits(Map<Long, Double> credits, List<Employee> employees,
                                                  Set<LocalDate> closedDays, LocalDate from, LocalDate to,
                                                  Map<Long, Integer> weeklyTargets) {
        long weekdays = closedDays.stream()
                .filter(d -> !d.isBefore(from) && !d.isAfter(to))
                .filter(d -> d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY)
                .count();
        if (weekdays == 0) return credits;
        Map<Long, Double> result = new HashMap<>(credits);
        for (Employee e : employees) {
            result.merge(e.getId(), weekdays * ShiftTemplates.targetHours(weeklyTargets, e.getId()) / 5.0, Double::sum);
        }
        return result;
    }

    /** Each absent day (except FOLGA) is credited at a fifth of the person's weekly target — 8h normally. */
    private Map<Long, Double> computeAbsenceCredits(
            List<EmployeeAbsence> absences, LocalDate weekStart, LocalDate weekEnd,
            Map<Long, Integer> weeklyTargets) {
        Map<Long, Double> credits = new HashMap<>();
        for (EmployeeAbsence a : absences) {
            if (a.getType() == AbsenceType.FOLGA) continue;
            LocalDate from = a.getStartDate().isBefore(weekStart) ? weekStart : a.getStartDate();
            LocalDate to   = a.getEndDate().isAfter(weekEnd)     ? weekEnd   : a.getEndDate();
            if (!from.isAfter(to)) {
                long days = ChronoUnit.DAYS.between(from, to) + 1;
                double perDay = ShiftTemplates.targetHours(weeklyTargets, a.getEmployeeId()) / 5.0;
                credits.merge(a.getEmployeeId(), days * perDay, Double::sum);
            }
        }
        return credits;
    }

    // ---------------------------------------------------------------- reduced hours (decision 036)

    /** Reduced-hours workers who still take weekends (target below 40h but at least 20h). Decision 038. */
    private static Set<Long> reducedHoursWeekendWorkers(List<Employee> employees, Map<Long, Integer> weeklyTargets) {
        Set<Long> ids = new HashSet<>();
        for (Employee e : employees) {
            int target = ShiftTemplates.targetHours(weeklyTargets, e.getId());
            if (target < ShiftTemplates.STANDARD_WEEKLY_HOURS && target >= ShiftTemplates.MIN_WEEKLY_HOURS_FOR_WEEKENDS) {
                ids.add(e.getId());
            }
        }
        return ids;
    }

    /**
     * Weekend candidates: the rotation pool minus reduced-hours workers whose last weekend was
     * fewer than {@link ShiftTemplates#REDUCED_HOURS_WEEKEND_EVERY_WEEKS} weeks ago. Once due they
     * are naturally among the longest-waiting, so they work one weekend in four. Decision 038.
     */
    private static List<Employee> weekendPool(List<Employee> rotationPool, Set<Long> reducedIds,
                                              Map<Long, LocalDate> lastWeekendWorked, LocalDate saturday) {
        if (reducedIds.isEmpty()) return rotationPool;
        LocalDate dueFrom = saturday.minusWeeks(ShiftTemplates.REDUCED_HOURS_WEEKEND_EVERY_WEEKS);
        return rotationPool.stream()
                .filter(e -> !reducedIds.contains(e.getId())
                        || !lastWeekendWorked.getOrDefault(e.getId(), LocalDate.MIN).isAfter(dueFrom))
                .toList();
    }

    /** Everyone whose weekly target is high enough to take part in the weekend/holiday rotation. */
    private static List<Employee> rotationPool(List<Employee> employees, Map<Long, Integer> weeklyTargets) {
        return employees.stream()
                .filter(e -> ShiftTemplates.targetHours(weeklyTargets, e.getId())
                        >= ShiftTemplates.MIN_WEEKLY_HOURS_FOR_WEEKENDS)
                .toList();
    }

    /**
     * For each reduced-hours worker, decide how many hours they work on each remaining weekday:
     * what's left of their target after the hours already in the accumulator (weekend, holiday,
     * locked days), spread evenly over the weekdays from {@code from} to Friday they can work —
     * not a holiday, not absent, not a folga. Whole hours, earlier days take the remainder, max 8.
     * A 30h week gives 6h a day; a 30h weekend week gives 17h over three days → 6, 6, 5.
     */
    private Map<Long, Map<LocalDate, Integer>> planReducedHours(
            List<Employee> employees, Map<Long, Integer> weeklyTargets, LocalDate from,
            Set<LocalDate> holidays, List<EmployeeAbsence> absences,
            Map<LocalDate, Set<Long>> folgas, WeekAccumulator accumulator) {

        Map<Long, Map<LocalDate, Integer>> plan = new HashMap<>();
        LocalDate monday = from.with(DayOfWeek.MONDAY);
        LocalDate friday = monday.plusDays(4);
        for (Employee emp : employees) {
            int target = ShiftTemplates.targetHours(weeklyTargets, emp.getId());
            if (target >= ShiftTemplates.STANDARD_WEEKLY_HOURS) continue;

            List<LocalDate> workable = new ArrayList<>();
            for (LocalDate d = from; !d.isAfter(friday); d = d.plusDays(1)) {
                if (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) continue;
                if (holidays.contains(d)) continue;
                if (absentEmployeesOn(absences, d).contains(emp.getId())) continue;
                if (folgas.getOrDefault(d, Set.of()).contains(emp.getId())) continue;
                workable.add(d);
            }

            Map<LocalDate, Integer> days = new HashMap<>();
            int remaining = target - (int) Math.round(accumulator.getWeeklyHours(emp.getId()));
            if (remaining > 0 && !workable.isEmpty()) {
                int base = remaining / workable.size();
                int extra = remaining % workable.size();
                for (int i = 0; i < workable.size(); i++) {
                    int hours = Math.min(8, base + (i < extra ? 1 : 0));
                    if (hours > 0) days.put(workable.get(i), hours);
                }
            }
            plan.put(emp.getId(), days);
        }
        return plan;
    }

    /**
     * Reduced-hours workers' hours for one day. Anyone with a plan but no hours that day is added
     * to {@code absent} so the filler leaves them off.
     */
    private static Map<Long, Integer> reducedHoursOn(
            Map<Long, Map<LocalDate, Integer>> reducedPlan, LocalDate date, Set<Long> absent) {
        Map<Long, Integer> today = new HashMap<>();
        reducedPlan.forEach((id, days) -> {
            Integer hours = days.get(date);
            if (hours != null && !absent.contains(id)) today.put(id, hours);
            else absent.add(id);
        });
        return today;
    }

    private Set<Long> absentEmployeesOn(List<EmployeeAbsence> absences, LocalDate date) {
        return absences.stream()
                .filter(a -> !date.isBefore(a.getStartDate()) && !date.isAfter(a.getEndDate()))
                .map(EmployeeAbsence::getEmployeeId)
                .collect(Collectors.toSet());
    }

    /**
     * Assigns 2 consecutive weekday folgas per worker, spreading evenly across Mon-Fri.
     * No more than 2 workers will be absent on any single day.
     * Workers sorted by ID; first available consecutive pair (Mon-Tue through Thu-Fri) is used.
     */
    private Map<LocalDate, Set<Long>> computeFolgaDays(
            List<Employee> folgaWorkers, LocalDate monday, Set<LocalDate> holidays, Set<Long> thuFriFirst) {
        // Reduced-hours weekend workers take Thursday-Friday off that week (decision 038), so they
        // go first and try that pair before the usual earliest-free pair.
        folgaWorkers = folgaWorkers.stream()
                .sorted(Comparator.comparing((Employee e) -> !thuFriFirst.contains(e.getId()))
                        .thenComparingLong(Employee::getId))
                .toList();
        LocalDate[] weekdays = new LocalDate[5];
        boolean[] isHoliday = new boolean[5];
        for (int i = 0; i < 5; i++) {
            weekdays[i] = monday.plusDays(i);
            isHoliday[i] = holidays.contains(weekdays[i]);
        }
        int[] folgaCount = new int[5];
        Map<LocalDate, Set<Long>> result = new HashMap<>();

        for (Employee worker : folgaWorkers) {
            boolean assigned = false;
            if (thuFriFirst.contains(worker.getId()) && !isHoliday[3] && !isHoliday[4]
                    && folgaCount[3] < 2 && folgaCount[4] < 2) {
                folgaCount[3]++;
                folgaCount[4]++;
                result.computeIfAbsent(weekdays[3], d -> new HashSet<>()).add(worker.getId());
                result.computeIfAbsent(weekdays[4], d -> new HashSet<>()).add(worker.getId());
                assigned = true;
            }
            // Prefer two consecutive non-holiday days. Folgas never land on a holiday — a
            // national holiday is a free day off, so the worker keeps both folgas. Decision 024.
            for (int i = 0; i <= 3 && !assigned; i++) {
                if (isHoliday[i] || isHoliday[i + 1]) continue;
                if (folgaCount[i] < 2 && folgaCount[i + 1] < 2) {
                    folgaCount[i]++;
                    folgaCount[i + 1]++;
                    result.computeIfAbsent(weekdays[i],     d -> new HashSet<>()).add(worker.getId());
                    result.computeIfAbsent(weekdays[i + 1], d -> new HashSet<>()).add(worker.getId());
                    assigned = true;
                }
            }
            // Fallback: if a holiday split the week so no consecutive non-holiday pair fits,
            // place two individual non-holiday days so the worker still gets both folgas.
            if (!assigned) {
                int placed = 0;
                for (int i = 0; i < 5 && placed < 2; i++) {
                    if (isHoliday[i] || folgaCount[i] >= 2) continue;
                    folgaCount[i]++;
                    result.computeIfAbsent(weekdays[i], d -> new HashSet<>()).add(worker.getId());
                    placed++;
                }
            }
        }
        return result;
    }
}
