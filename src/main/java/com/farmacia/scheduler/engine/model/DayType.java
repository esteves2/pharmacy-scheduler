package com.farmacia.scheduler.engine.model;

public enum DayType {
    WEEKDAY, SATURDAY, SUNDAY, HOLIDAY,
    /** A holiday the pharmacy is closed: nobody works, no coverage checks (decision 043). */
    CLOSED
}