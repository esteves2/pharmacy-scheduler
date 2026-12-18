package com.farmacia.scheduler.api.dto;

import java.time.LocalDate;

public record WorkingHoursResponse(
        Long id,
        Long employeeId,
        LocalDate startDate,
        LocalDate endDate,
        int weeklyHours,
        String note) {}
