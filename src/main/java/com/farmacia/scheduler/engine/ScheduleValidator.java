package com.farmacia.scheduler.engine;

import com.farmacia.scheduler.engine.model.*;

import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

public class ScheduleValidator {

    public List<ValidationMessage> validate(
            List<DayPlan> days,
            WeekAccumulator accumulator,
            Map<Long, String> idToName,
            Map<Long, Double> absenceCredits) {
        return validate(days, accumulator, idToName, absenceCredits, Map.of());
    }

    /**
     * Hours are checked against each employee's own weekly target (40h unless a reduced-hours
     * period applies): over the target is an ERROR, more than 3h under it a WARNING. Decision 036.
     */
    public List<ValidationMessage> validate(
            List<DayPlan> days,
            WeekAccumulator accumulator,
            Map<Long, String> idToName,
            Map<Long, Double> absenceCredits,
            Map<Long, Integer> weeklyTargets) {

        List<ValidationMessage> messages = new ArrayList<>();

        for (DayPlan day : days) {
            validateDay(day, messages);
        }

        for (Map.Entry<Long, Double> entry : accumulator.getAllWeeklyHours().entrySet()) {
            long employeeId = entry.getKey();
            double worked = entry.getValue();
            double effective = worked + absenceCredits.getOrDefault(employeeId, 0.0);
            String name = idToName.getOrDefault(employeeId, "Funcionário " + employeeId);
            int target = ShiftTemplates.targetHours(weeklyTargets, employeeId);
            double floor = ShiftTemplates.undertimeFloor(target);

            if (worked > target) {
                messages.add(ValidationMessage.error(null, null,
                        name + " ultrapassa " + target + "h (" + worked + "h)"));
            } else if (effective < floor) {
                messages.add(ValidationMessage.warning(null, null,
                        name + " abaixo de " + (int) floor + "h (" + effective + "h efectivas)"));
            }
        }

        return consolidate(messages);
    }

    /**
     * Collapses duplicate messages (same severity + text) into a single entry.
     * Repeated issues across multiple days are noted once with a count and date list.
     */
    private List<ValidationMessage> consolidate(List<ValidationMessage> raw) {
        // Preserve insertion order; key = severity + message text
        Map<String, List<ValidationMessage>> groups = new LinkedHashMap<>();
        for (ValidationMessage m : raw) {
            String key = m.getSeverity() + "|" + m.getMessage();
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(m);
        }

        List<ValidationMessage> result = new ArrayList<>();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("d/MM");

        for (List<ValidationMessage> group : groups.values()) {
            if (group.size() == 1) {
                result.add(group.getFirst());
            } else {
                ValidationMessage first = group.getFirst();
                List<String> dates = group.stream()
                        .filter(m -> m.getDate() != null)
                        .map(m -> m.getDate().format(fmt))
                        .distinct()
                        .sorted()
                        .collect(Collectors.toList());
                String suffix = dates.isEmpty()
                        ? " [×" + group.size() + "]"
                        : " [×" + group.size() + " — " + String.join(", ", dates) + "]";
                result.add(new ValidationMessage(first.getSeverity(), null, null, first.getMessage() + suffix));
            }
        }
        return result;
    }

    private void validateDay(DayPlan day, List<ValidationMessage> messages) {
        if (day.getDayType() == DayType.CLOSED) return;   // closed holiday: nobody should work
        int openHour = openHour();
        int closeHour = closeHour(day.getDayType());

        for (int hour = openHour; hour < closeHour; hour++) {
            int headcount = day.headcountAtHour(hour);
            long farmaceuticas = day.farmaceuticasAtHour(hour);
            int minimum = minimumHeadcount(day.getDayType(), hour);
            int target = targetHeadcount(day.getDayType(), hour);

            if (farmaceuticas == 0) {
                messages.add(ValidationMessage.error(day.getDate(), hour,
                        "Nenhuma farmacêutica presente"));
            }
            if (headcount < minimum) {
                messages.add(ValidationMessage.error(day.getDate(), hour,
                        "Só " + headcount + " pessoas ao serviço (mínimo " + minimum + ")"));
            } else if (headcount < target) {
                messages.add(ValidationMessage.info(day.getDate(), hour,
                        "Só " + headcount + " pessoas ao serviço (objetivo " + target + ")"));
            }
        }
    }

    private int openHour() {
        return 8;
    }

    private int closeHour(DayType dayType) {
        return switch (dayType) {
            case WEEKDAY, SATURDAY -> 22;
            case SUNDAY, HOLIDAY -> 20;
            case CLOSED -> 8;
        };
    }

    private int minimumHeadcount(DayType dayType, int hour) {
        if (dayType == DayType.SUNDAY || dayType == DayType.HOLIDAY || dayType == DayType.SATURDAY) {
            return 2;
        }
        // WEEKDAY
        if (hour < 10) return 2;
        if (hour < 18) return 3;
        return 2;
    }

    private int targetHeadcount(DayType dayType, int hour) {
        if (dayType == DayType.SUNDAY || dayType == DayType.HOLIDAY || dayType == DayType.SATURDAY) {
            return 2;
        }
        // WEEKDAY
        if (hour < 9)  return 2;
        if (hour < 10) return 3;
        if (hour < 18) return 4;
        if (hour < 19) return 3;
        return 2;
    }
}