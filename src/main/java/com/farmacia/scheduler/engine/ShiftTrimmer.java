package com.farmacia.scheduler.engine;

import com.farmacia.scheduler.engine.model.*;
import com.farmacia.scheduler.model.Role;

import java.util.*;

public class ShiftTrimmer {

    public void trim(
            List<DayPlan> days,
            WeekAccumulator accumulator,
            List<ValidationMessage> messages,
            Map<Long, String> idToName) {
        trim(days, accumulator, messages, idToName, Map.of());
    }

    /**
     * Removes the safest assignments from anyone over their weekly cap. The cap is the
     * employee's own weekly target — 40h by default, less for a reduced-hours period
     * (decision 036).
     */
    public void trim(
            List<DayPlan> days,
            WeekAccumulator accumulator,
            List<ValidationMessage> messages,
            Map<Long, String> idToName,
            Map<Long, Integer> weeklyTargets) {

        boolean changed = true;
        while (changed) {
            changed = false;

            List<Long> overTarget = accumulator.getAllWeeklyHours().entrySet().stream()
                    .filter(entry -> entry.getValue() > ShiftTemplates.targetHours(weeklyTargets, entry.getKey()))
                    .sorted(Map.Entry.<Long, Double>comparingByValue().reversed()
                            .thenComparing(Map.Entry.comparingByKey()))
                    .map(Map.Entry::getKey)
                    .toList();

            if (overTarget.isEmpty()) {
                return;
            }

            for (Long employeeId : overTarget) {
                double currentHours = accumulator.getWeeklyHours(employeeId);
                int cap = ShiftTemplates.targetHours(weeklyTargets, employeeId);
                SlotAssignment removed = removeBestCandidate(employeeId, currentHours - cap, days);
                if (removed != null) {
                    accumulator.removeHours(employeeId, removed.hoursWorked());
                    changed = true;
                    break; // restart outer loop — recompute over-target list
                }
            }

            // If no employee could be trimmed, surface warnings
            if (!changed) {
                for (Long employeeId : overTarget) {
                    String name = idToName.getOrDefault(employeeId, "Employee " + employeeId);
                    int cap = ShiftTemplates.targetHours(weeklyTargets, employeeId);
                    messages.add(ValidationMessage.warning(null, null,
                            name + " exceeds " + cap + "h but cannot be safely trimmed"));
                }
            }
        }
    }

    private SlotAssignment removeBestCandidate(long employeeId, double excess, List<DayPlan> days) {
        List<Candidate> safeCandidates = new ArrayList<>();
        for (DayPlan day : days) {
            for (SlotAssignment slot : day.getAssignments()) {
                if (slot.getEmployeeId() != employeeId) continue;
                if (!isSafeToRemove(slot, day)) continue;
                safeCandidates.add(new Candidate(slot, day));
            }
        }

        if (safeCandidates.isEmpty()) {
            return null;
        }

        // Prefer the smallest removal that covers the excess (brings employee to their cap).
        Optional<Candidate> sufficient = safeCandidates.stream()
                .filter(c -> c.slot.hoursWorked() >= excess)
                .min(Comparator.comparingDouble(c -> c.slot.hoursWorked()));

        Candidate chosen = sufficient.orElseGet(() ->
                // Nothing covers the excess alone — take the largest available
                // to make maximum progress toward the cap.
                safeCandidates.stream()
                        .max(Comparator.comparingDouble(c -> c.slot.hoursWorked()))
                        .orElseThrow()
        );

        chosen.day.removeAssignment(chosen.slot);
        return chosen.slot;
    }

    private record Candidate(SlotAssignment slot, DayPlan day) {}

    private boolean isSafeToRemove(SlotAssignment slot, DayPlan day) {
        for (int hour = slot.getStartTime().getHour(); hour < slot.getEndTime().getHour(); hour++) {
            if (slot.getBreakStart() != null
                    && hour >= slot.getBreakStart().getHour()
                    && hour < slot.getBreakEnd().getHour()) {
                continue;
            }

            int currentHeadcount = day.headcountAtHour(hour);
            int minimumForHour = minimumHeadcount(hour, day.getDayType());
            if (currentHeadcount - 1 < minimumForHour) {
                return false;
            }

            if (slot.getEmployeeRole() == Role.F) {
                if (day.farmaceuticasAtHour(hour) - 1 < 1) {
                    return false;
                }
            }
        }
        return true;
    }

    private int minimumHeadcount(int hour, DayType dayType) {
        if (dayType != DayType.WEEKDAY) return 2;
        if (hour < 10) return 2;
        if (hour < 18) return 3;
        return 2;
    }
}
