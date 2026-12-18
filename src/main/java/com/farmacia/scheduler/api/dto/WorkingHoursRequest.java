package com.farmacia.scheduler.api.dto;

import java.time.LocalDate;

public record WorkingHoursRequest(
        LocalDate startDate,
        LocalDate endDate,
        Integer weeklyHours,
        String note) {}
