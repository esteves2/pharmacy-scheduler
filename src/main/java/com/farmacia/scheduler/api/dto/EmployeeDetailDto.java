package com.farmacia.scheduler.api.dto;

/**
 * holidaysRemaining is editable: on update the server stores the difference from the computed
 * balance as a manual adjustment for the current year (decision 035).
 * weeklyHours is read-only here — today's contracted hours (40 unless a reduced-hours period
 * covers today); periods are managed via /api/employees/{id}/working-hours (decision 036).
 * fixedShift is read-only too — today's fixed weekday shift as 'HH:MM-HH:MM', or null; periods
 * are managed via /api/employees/{id}/fixed-schedule (decision 040).
 */
public record EmployeeDetailDto(
        Long id,
        String name,
        String role,
        String phone,
        String email,
        String notes,
        String birthday,
        int holidaysUsed,
        int holidaysRemaining,
        int weeklyHours,
        String fixedShift) {}
