package com.farmacia.scheduler.repository;

import com.farmacia.scheduler.model.FixedSchedule;
import lombok.NonNull;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FixedScheduleRepository extends JpaRepository<@NonNull FixedSchedule, @NonNull Long> {

    List<FixedSchedule> findByEmployeeIdOrderByStartDateDesc(Long employeeId);
}
