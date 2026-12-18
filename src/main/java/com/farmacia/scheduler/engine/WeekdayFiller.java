package com.farmacia.scheduler.engine;

import com.farmacia.scheduler.engine.model.*;
import com.farmacia.scheduler.model.Employee;
import com.farmacia.scheduler.model.Role;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

public class WeekdayFiller {

    /**
     * Fills one weekday.
     *
     * @param slotOwnerForWeek    mutable map (slot index → employee ID) shared across all weekday
     *                            calls for the same week. Ownership is recorded via putIfAbsent on
     *                            the first day a slot is filled, then respected on subsequent days.
     * @param hadBreakShiftLastWeek employees who worked a break-shift last week; they are
     *                            deprioritised for break slots (slots 2 and 3) this week.
     */
    public DayPlan fillWeekday(
            LocalDate date,
            DayType dayType,
            List<Employee> employees,
            Set<Long> absentEmployeeIds,
            WeekAccumulator accumulator,
            Map<Integer, Long> slotOwnerForWeek,
            Set<Long> hadBreakShiftLastWeek,
            Set<Long> weekendWorkerIds,
            Map<Long, Integer> breaksThisWeek,
            List<ValidationMessage> messages) {
        return fillWeekday(date, dayType, employees, absentEmployeeIds, accumulator, slotOwnerForWeek,
                hadBreakShiftLastWeek, weekendWorkerIds, breaksThisWeek, messages, Map.of(), Map.of());
    }

    public DayPlan fillWeekday(
            LocalDate date,
            DayType dayType,
            List<Employee> employees,
            Set<Long> absentEmployeeIds,
            WeekAccumulator accumulator,
            Map<Integer, Long> slotOwnerForWeek,
            Set<Long> hadBreakShiftLastWeek,
            Set<Long> weekendWorkerIds,
            Map<Long, Integer> breaksThisWeek,
            List<ValidationMessage> messages,
            Map<Long, Integer> weeklyTargets,
            Map<Long, Integer> reducedHoursToday) {
        return fillWeekday(date, dayType, employees, absentEmployeeIds, accumulator, slotOwnerForWeek,
                hadBreakShiftLastWeek, weekendWorkerIds, breaksThisWeek, messages, weeklyTargets,
                reducedHoursToday, Map.of());
    }

    /**
     * @param weeklyTargets      employee → weekly hours, for anyone not on the standard 40h.
     * @param reducedHoursToday  reduced-hours workers who work today → their hours today. They work
     *                           a straight shift from 09:00 and never take the 08:00 opening or
     *                           22:00 closing anchors. Decisions 036 and 039.
     * @param fixedToday         workers on a fixed schedule today → {start, end}. They work exactly
     *                           that and take the midday slot closest to it. Decision 040.
     */
    public DayPlan fillWeekday(
            LocalDate date,
            DayType dayType,
            List<Employee> employees,
            Set<Long> absentEmployeeIds,
            WeekAccumulator accumulator,
            Map<Integer, Long> slotOwnerForWeek,
            Set<Long> hadBreakShiftLastWeek,
            Set<Long> weekendWorkerIds,
            Map<Long, Integer> breaksThisWeek,
            List<ValidationMessage> messages,
            Map<Long, Integer> weeklyTargets,
            Map<Long, Integer> reducedHoursToday,
            Map<Long, LocalTime[]> fixedToday) {

        DayPlan plan = new DayPlan(date, dayType);
        Map<Long, Employee> byId = new HashMap<>();
        employees.forEach(e -> byId.put(e.getId(), e));

        // --- Reduced hours: a straight shift of today's share from 09:00 ---
        for (Map.Entry<Long, Integer> r : reducedHoursToday.entrySet()) {
            Employee emp = byId.get(r.getKey());
            if (emp == null || absentEmployeeIds.contains(emp.getId())) continue;
            LocalTime start = ShiftTemplates.REDUCED_HOURS_START;
            place(plan, accumulator, emp, date, start, start.plusHours(r.getValue()), null, null);
        }

        // --- Fixed schedules: exactly their own shift ---
        for (Map.Entry<Long, LocalTime[]> f : fixedToday.entrySet()) {
            Employee emp = byId.get(f.getKey());
            if (emp == null || absentEmployeeIds.contains(emp.getId()) || plan.hasEmployee(emp.getId())) continue;
            place(plan, accumulator, emp, date, f.getValue()[0], f.getValue()[1], null, null);
        }

        // --- Today's midday layout, from how many full-length people are in ---
        long fullLength = employees.stream()
                .filter(e -> !absentEmployeeIds.contains(e.getId()))
                .filter(e -> !reducedHoursToday.containsKey(e.getId()))
                .count();
        LinkedHashMap<Integer, LocalTime[]> midday =
                ShiftTemplates.middayLayout((int) fullLength - 4, !reducedHoursToday.isEmpty());
        // Each fixed-schedule worker present takes the midday shift closest to their own.
        for (Long fixedId : fixedToday.keySet()) {
            if (!plan.hasEmployee(fixedId) || midday.isEmpty()) continue;
            LocalTime[] own = fixedToday.get(fixedId);
            Integer closest = null;
            long best = Long.MAX_VALUE;
            for (Map.Entry<Integer, LocalTime[]> m : midday.entrySet()) {
                long distance = Math.abs(minutes(m.getValue()[0]) - minutes(own[0]))
                        + Math.abs(minutes(m.getValue()[1]) - minutes(own[1]));
                // On a tie, give up the shift that ends earlier: the later one covers 18-19.
                if (distance < best || (distance == best && closest != null
                        && m.getValue()[1].isBefore(midday.get(closest)[1]))) {
                    best = distance;
                    closest = m.getKey();
                }
            }
            midday.remove(closest);
        }

        // Fill order: openers, the early/middle midday slots, closers, the late midday slot.
        LinkedHashMap<Integer, LocalTime[]> slots = new LinkedHashMap<>();
        slots.put(0, ShiftTemplates.OPENING);
        slots.put(1, ShiftTemplates.OPENING);
        if (midday.containsKey(ShiftTemplates.SLOT_EARLY)) slots.put(ShiftTemplates.SLOT_EARLY, midday.get(ShiftTemplates.SLOT_EARLY));
        if (midday.containsKey(ShiftTemplates.SLOT_MIDDLE)) slots.put(ShiftTemplates.SLOT_MIDDLE, midday.get(ShiftTemplates.SLOT_MIDDLE));
        slots.put(4, ShiftTemplates.CLOSING);
        slots.put(5, ShiftTemplates.CLOSING);
        if (midday.containsKey(ShiftTemplates.SLOT_LATE)) slots.put(ShiftTemplates.SLOT_LATE, midday.get(ShiftTemplates.SLOT_LATE));

        for (Map.Entry<Integer, LocalTime[]> entry : slots.entrySet()) {
            int i = entry.getKey();
            LocalTime[] slot = entry.getValue();
            LocalTime start      = slot[0];
            LocalTime end        = slot[1];
            LocalTime breakStart = slot[2];
            LocalTime breakEnd   = slot[3];

            Employee pick = pickEmployee(
                    i, employees, absentEmployeeIds, plan, accumulator,
                    breakStart, slotOwnerForWeek, hadBreakShiftLastWeek, weekendWorkerIds,
                    reducedHoursToday.keySet());

            if (pick == null) {
                // Only the opening and closing anchors are essential; an empty midday slot means
                // the day is short and the validator's headcount checks report it.
                if (i == 0 || i == 1 || i == 4 || i == 5) {
                    messages.add(ValidationMessage.warning(date, start.getHour(),
                            "Could not fill slot " + start + "-" + end + " (no available employees)"));
                }
                continue;
            }

            // Record slot ownership the first time this slot is filled this week.
            slotOwnerForWeek.putIfAbsent(i, pick.getId());

            // --- Weekly break budget (max 2 lunch breaks per person per week) ---
            // Past the budget, swap the break shift for the straight variant of the same window:
            // 10-19 break -> 11-19 (still covers the 18-19 shoulder), 09-18 break -> 09-17.
            // See decision 019.
            LocalTime aStart = start, aEnd = end, aBrkStart = breakStart, aBrkEnd = breakEnd;
            if (breakStart != null) {
                int used = breaksThisWeek.getOrDefault(pick.getId(), 0);
                if (used >= 2) {
                    aBrkStart = null;
                    aBrkEnd = null;
                    if (start.getHour() == 10) {
                        aStart = LocalTime.of(11, 0);
                        aEnd = LocalTime.of(19, 0);
                    } else if (start.getHour() == 9) {
                        aEnd = LocalTime.of(17, 0);
                    }
                } else {
                    breaksThisWeek.put(pick.getId(), used + 1);
                }
            }
            place(plan, accumulator, pick, date, aStart, aEnd, aBrkStart, aBrkEnd);
        }

        // --- Overstaffing: absorb every otherwise-idle worker with an extra midday shift ---
        // Fires only for workers still unassigned today whose extra 8h keeps them within their
        // weekly target, most under-allocated first. See decisions 017 and 020.
        for (int placed = 0; ; placed++) {
            Employee extra = employees.stream()
                    .filter(emp -> !absentEmployeeIds.contains(emp.getId()))
                    .filter(emp -> !plan.hasEmployee(emp.getId()))
                    .filter(emp -> accumulator.getWeeklyHours(emp.getId()) + 8
                            <= ShiftTemplates.targetHours(weeklyTargets, emp.getId()))
                    .min(Comparator
                            .comparingDouble((Employee emp) ->
                                    accumulator.getPriorWeeksHours(emp.getId())
                                    + accumulator.getWeeklyHours(emp.getId()))
                            .thenComparingLong(Employee::getId))
                    .orElse(null);
            if (extra == null) break;
            LocalTime[] shift = ShiftTemplates.EXTRA_MIDDAY_SHIFTS[placed % ShiftTemplates.EXTRA_MIDDAY_SHIFTS.length];
            place(plan, accumulator, extra, date, shift[0], shift[1], null, null);
        }

        return plan;
    }

    private static void place(DayPlan plan, WeekAccumulator accumulator, Employee emp, LocalDate date,
                              LocalTime start, LocalTime end, LocalTime breakStart, LocalTime breakEnd) {
        SlotAssignment assignment = new SlotAssignment(
                emp.getId(), emp.getName(), emp.getRole(), date, start, end, breakStart, breakEnd);
        plan.addAssignment(assignment);
        accumulator.addHours(emp.getId(), assignment.hoursWorked());
    }

    private static int minutes(LocalTime t) {
        return t.getHour() * 60 + t.getMinute();
    }

    private Employee pickEmployee(
            int slotIndex,
            List<Employee> employees,
            Set<Long> absentToday,
            DayPlan plan,
            WeekAccumulator accumulator,
            LocalTime breakStart,
            Map<Integer, Long> slotOwnerForWeek,
            Set<Long> hadBreakShiftLastWeek,
            Set<Long> weekendWorkerIds,
            Set<Long> reducedToday) {

        // Opening (08-16) and closing (14-22) anchors need full-length shifts.
        boolean anchorSlot = slotIndex == 0 || slotIndex == 1 || slotIndex == 4 || slotIndex == 5;
        final Set<Long> absentEmployeeIds;
        if (anchorSlot && !reducedToday.isEmpty()) {
            Set<Long> excluded = new HashSet<>(absentToday);
            excluded.addAll(reducedToday);
            absentEmployeeIds = excluded;
        } else {
            absentEmployeeIds = absentToday;
        }

        // --- Same-slot-all-week: if a slot owner was recorded from a prior day, use them first ---
        Long ownerId = slotOwnerForWeek.get(slotIndex);
        if (ownerId != null && !absentEmployeeIds.contains(ownerId) && !plan.hasEmployee(ownerId)) {
            return employees.stream()
                    .filter(emp -> emp.getId().equals(ownerId))
                    .findFirst()
                    .orElse(null);
        }

        // --- Build candidate pool ---
        // Exclude: absent, already working today, and employees whose slot is owned by a different slot
        // (they should be available for their own slot, not stolen by this one).
        Set<Long> ownedElsewhere = new HashSet<>();
        for (Map.Entry<Integer, Long> entry : slotOwnerForWeek.entrySet()) {
            if (entry.getKey() != slotIndex) {
                ownedElsewhere.add(entry.getValue());
            }
        }

        List<Employee> candidates = employees.stream()
                .filter(emp -> !absentEmployeeIds.contains(emp.getId()))
                .filter(emp -> !plan.hasEmployee(emp.getId()))
                .filter(emp -> !ownedElsewhere.contains(emp.getId()))
                .sorted(Comparator
                        .comparingDouble((Employee emp) ->
                                accumulator.getPriorWeeksHours(emp.getId())
                                + accumulator.getWeeklyHours(emp.getId()))
                        .thenComparingLong(Employee::getId))
                .toList();

        // If no candidates (all owned by other slots or absent), relax the ownedElsewhere constraint.
        if (candidates.isEmpty()) {
            candidates = employees.stream()
                    .filter(emp -> !absentEmployeeIds.contains(emp.getId()))
                    .filter(emp -> !plan.hasEmployee(emp.getId()))
                    .sorted(Comparator
                            .comparingDouble((Employee emp) ->
                                    accumulator.getPriorWeeksHours(emp.getId())
                                    + accumulator.getWeeklyHours(emp.getId()))
                            .thenComparingLong(Employee::getId))
                    .toList();
        }

        if (candidates.isEmpty()) {
            return null;
        }

        // --- No-consecutive-break-shift rule ---
        // For break slots (breakStart != null), prefer candidates who did NOT have a break shift last week.
        List<Employee> finalCandidates = candidates;
        if (breakStart != null && !hadBreakShiftLastWeek.isEmpty()) {
            List<Employee> noBreakVeterans = candidates.stream()
                    .filter(emp -> !hadBreakShiftLastWeek.contains(emp.getId()))
                    .toList();
            if (!noBreakVeterans.isEmpty()) {
                finalCandidates = noBreakVeterans;
            }
        }

        // --- F-coverage invariant, anchored on non-weekend pharmacists ---
        // Every open hour needs at least one F. With the fixed weekday templates this
        // reduces to two mandatory groups: an F in {slot0, slot1} (08-16, the only cover
        // of the 08:00 opening hour) and an F in {slot4, slot5} (14-22, the only cover of
        // the 19-22 closing block). A morning F plus an evening F span the whole 08-22 day.
        // Prefer pharmacists NOT working this weekend as the anchors, so their slots stay
        // covered on the weekend-workers' folga days; reserve one stable F for the evening.
        boolean inMorningGroup = (slotIndex == 0 || slotIndex == 1);
        boolean inEveningGroup = (slotIndex == 4 || slotIndex == 5);
        boolean morningHasF = plan.farmaceuticasAtHour(8) > 0;   // opening hour
        boolean eveningHasF = plan.farmaceuticasAtHour(21) > 0;  // closing hour

        List<Employee> stableFs = finalCandidates.stream()
                .filter(emp -> emp.getRole() == Role.F && !weekendWorkerIds.contains(emp.getId()))
                .toList();
        List<Employee> anyFs = finalCandidates.stream()
                .filter(emp -> emp.getRole() == Role.F)
                .toList();

        // Keep a stable (non-weekend) F for the evening anchor while it is still ahead.
        int reserve = 0;
        if (!eveningHasF && !inEveningGroup && slotIndex < 4) reserve++;

        // The last slot able to satisfy an unmet group must take an F.
        boolean lastChanceMorning = inMorningGroup && !morningHasF && slotIndex == 1;
        boolean lastChanceEvening = inEveningGroup && !eveningHasF && slotIndex == 5;

        // Take an F for a mandatory slot when it is the last chance, or when satisfying
        // the group now still leaves a stable F for the evening anchor.
        boolean wantF = lastChanceMorning || lastChanceEvening
                || (inMorningGroup && !morningHasF && stableFs.size() - 1 >= reserve)
                || (inEveningGroup && !eveningHasF);

        if (wantF) {
            if (!stableFs.isEmpty()) return stableFs.get(0);   // prefer a non-weekend F
            if (!anyFs.isEmpty()) return anyFs.get(0);         // fall back to any F
        }

        // Non-mandatory or already-satisfied slot: do not spend a stable F that the evening
        // anchor still needs — hand the slot to anyone who is not a reserved stable F.
        Employee best = finalCandidates.getFirst();
        boolean bestIsStableF = best.getRole() == Role.F && !weekendWorkerIds.contains(best.getId());
        if (bestIsStableF && stableFs.size() <= reserve) {
            Optional<Employee> alt = finalCandidates.stream()
                    .filter(emp -> !(emp.getRole() == Role.F && !weekendWorkerIds.contains(emp.getId())))
                    .findFirst();
            if (alt.isPresent()) {
                return alt.get();
            }
        }
        return best;
    }
}
