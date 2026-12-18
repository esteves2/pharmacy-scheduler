package com.farmacia.scheduler.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * A period in which an employee works a non-standard number of hours per week
 * (reduced hours, breastfeeding schedule, part-time). Outside any period the
 * employee works the standard 40h. See decisions/036.
 */
@Entity
@Table(name = "working_hours")
@Getter @Setter @NoArgsConstructor
public class WorkingHours {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** Null = open-ended. */
    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "weekly_hours", nullable = false)
    private Integer weeklyHours;

    private String note;

    public boolean coversDate(LocalDate date) {
        return !date.isBefore(startDate) && (endDate == null || !date.isAfter(endDate));
    }
}
