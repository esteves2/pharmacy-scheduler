package com.farmacia.scheduler.repository;

import com.farmacia.scheduler.model.WorkingHours;
import lombok.NonNull;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface WorkingHoursRepository extends JpaRepository<@NonNull WorkingHours, @NonNull Long> {

    @Query("SELECT w FROM WorkingHours w WHERE w.startDate <= :date AND (w.endDate IS NULL OR w.endDate >= :date)")
    List<WorkingHours> findActiveOn(@Param("date") LocalDate date);

    List<WorkingHours> findByEmployeeIdOrderByStartDateDesc(Long employeeId);
}
