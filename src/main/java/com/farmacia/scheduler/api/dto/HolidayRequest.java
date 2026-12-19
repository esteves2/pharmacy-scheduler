package com.farmacia.scheduler.api.dto;

import java.time.LocalDate;

/** closed: null keeps the current value on update and means open (reduced crew) on create. */
public record HolidayRequest(LocalDate date, String name, Boolean closed) {}
