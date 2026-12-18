package com.farmacia.scheduler.api.dto;

import java.time.LocalDate;

/** startTime / endTime as 'HH:MM'. Decision 040. */
public record FixedScheduleRequest(
        LocalDate startDate,
        LocalDate endDate,
        String startTime,
        String endTime,
        String note) {}
