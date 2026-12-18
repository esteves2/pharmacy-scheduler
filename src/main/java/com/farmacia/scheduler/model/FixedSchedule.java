package com.farmacia.scheduler.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * A period in which an employee works the same shift Monday to Friday and no weekends or
 * public holidays (Jéssica's 10-18 from January 2027). See decisions/040.
 */
@Entity
@Table(name = "fixed_schedule")
@Getter @Setter @NoArgsConstructor
public class FixedSchedule {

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

    /** 'HH:MM'. */
    @Column(name = "start_time", nullable = false)
    private String startTime;

    /** 'HH:MM'. */
    @Column(name = "end_time", nullable = false)
    private String endTime;

    private String note;
}
