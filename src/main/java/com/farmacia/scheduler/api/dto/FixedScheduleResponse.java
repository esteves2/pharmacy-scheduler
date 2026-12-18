package com.farmacia.scheduler.api.dto;

import java.time.LocalDate;

public record FixedScheduleResponse(
        Long id,
        Long employeeId,
        LocalDate startDate,
        LocalDate endDate,
        String startTime,
        String endTime,
        String note) {}
