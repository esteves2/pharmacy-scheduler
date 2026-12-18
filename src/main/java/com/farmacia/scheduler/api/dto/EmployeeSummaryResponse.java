package com.farmacia.scheduler.api.dto;

/** targetHours: the employee's weekly hours that week (40, or a reduced-hours period). */
public record EmployeeSummaryResponse(
        EmployeeDto employee,
        double weeklyHours,
        double effectiveHours,
        String status,
        int targetHours) {}
