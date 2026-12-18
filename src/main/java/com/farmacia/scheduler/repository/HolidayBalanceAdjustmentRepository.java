package com.farmacia.scheduler.repository;

import com.farmacia.scheduler.model.HolidayBalanceAdjustment;
import lombok.NonNull;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HolidayBalanceAdjustmentRepository extends JpaRepository<@NonNull HolidayBalanceAdjustment, @NonNull Long> {

    List<HolidayBalanceAdjustment> findByYear(Integer year);

    Optional<HolidayBalanceAdjustment> findByEmployeeIdAndYear(Long employeeId, Integer year);
}
