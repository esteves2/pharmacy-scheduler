package com.farmacia.scheduler.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Manual correction to one employee's vacation balance for one calendar year, in days.
 * Remaining = 22 + days - férias used. See decisions/035.
 */
@Entity
@Table(name = "holiday_balance_adjustment")
@Getter @Setter @NoArgsConstructor
public class HolidayBalanceAdjustment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(nullable = false)
    private Integer year;

    @Column(nullable = false)
    private Integer days;
}
