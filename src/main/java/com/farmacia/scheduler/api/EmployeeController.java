package com.farmacia.scheduler.api;

import com.farmacia.scheduler.api.dto.EmployeeDetailDto;
import com.farmacia.scheduler.api.dto.FixedScheduleRequest;
import com.farmacia.scheduler.api.dto.FixedScheduleResponse;
import com.farmacia.scheduler.api.dto.WorkingHoursRequest;
import com.farmacia.scheduler.api.dto.WorkingHoursResponse;
import com.farmacia.scheduler.engine.ShiftTemplates;
import com.farmacia.scheduler.model.*;
import com.farmacia.scheduler.repository.AbsenceRepository;
import com.farmacia.scheduler.repository.EmployeeRepository;
import com.farmacia.scheduler.repository.FixedScheduleRepository;
import com.farmacia.scheduler.repository.HolidayBalanceAdjustmentRepository;
import com.farmacia.scheduler.repository.HolidayRepository;
import com.farmacia.scheduler.repository.WorkingHoursRepository;
import com.farmacia.scheduler.service.HolidayGeneratorService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    static final int HOLIDAY_ENTITLEMENT = 22;
    static final int MIN_WEEKLY_HOURS = 4;

    private final EmployeeRepository employeeRepository;
    private final AbsenceRepository absenceRepository;
    private final HolidayBalanceAdjustmentRepository adjustmentRepository;
    private final WorkingHoursRepository workingHoursRepository;
    private final HolidayRepository holidayRepository;
    private final HolidayGeneratorService holidayGeneratorService;
    private final FixedScheduleRepository fixedScheduleRepository;

    public EmployeeController(EmployeeRepository employeeRepository,
                              AbsenceRepository absenceRepository,
                              HolidayBalanceAdjustmentRepository adjustmentRepository,
                              WorkingHoursRepository workingHoursRepository,
                              HolidayRepository holidayRepository,
                              HolidayGeneratorService holidayGeneratorService,
                              FixedScheduleRepository fixedScheduleRepository) {
        this.employeeRepository = employeeRepository;
        this.absenceRepository = absenceRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.workingHoursRepository = workingHoursRepository;
        this.holidayRepository = holidayRepository;
        this.holidayGeneratorService = holidayGeneratorService;
        this.fixedScheduleRepository = fixedScheduleRepository;
    }

    @GetMapping
    public List<EmployeeDetailDto> list() {
        int year = LocalDate.now().getYear();
        Map<Long, Integer> used = computeHolidaysUsed(year);
        Map<Long, Integer> adjustments = adjustmentsFor(year);
        Map<Long, Integer> hoursToday = weeklyHoursOn(LocalDate.now());
        Map<Long, String> fixedToday = fixedShiftsOn(LocalDate.now());
        return employeeRepository.findAll().stream()
                .sorted(Comparator.comparing(Employee::getId))
                .map(emp -> toDetail(emp,
                        used.getOrDefault(emp.getId(), 0),
                        adjustments.getOrDefault(emp.getId(), 0),
                        hoursToday.getOrDefault(emp.getId(), ShiftTemplates.STANDARD_WEEKLY_HOURS),
                        fixedToday.get(emp.getId())))
                .toList();
    }

    @GetMapping("/{id}")
    public EmployeeDetailDto get(@PathVariable Long id) {
        return toDetail(findEmployee(id));
    }

    /**
     * Updates the employee's details. holidaysRemaining is treated as the balance the manager
     * wants to see this year: the difference from the computed balance is stored as an
     * adjustment, so férias entered later keep counting down from it (decision 035).
     */
    @PutMapping("/{id}")
    @Transactional
    public EmployeeDetailDto update(@PathVariable Long id, @RequestBody EmployeeDetailDto request) {
        Employee emp = findEmployee(id);
        emp.setName(request.name());
        emp.setRole(Role.valueOf(request.role()));
        emp.setPhone(request.phone());
        emp.setEmail(request.email());
        emp.setNotes(request.notes());
        emp.setBirthday(request.birthday() != null ? LocalDate.parse(request.birthday()) : null);
        Employee saved = employeeRepository.save(emp);

        int year = LocalDate.now().getYear();
        int used = computeHolidaysUsed(year).getOrDefault(id, 0);
        int adjustment = request.holidaysRemaining() - (HOLIDAY_ENTITLEMENT - used);
        Optional<HolidayBalanceAdjustment> existing = adjustmentRepository.findByEmployeeIdAndYear(id, year);
        if (adjustment == 0) {
            existing.ifPresent(adjustmentRepository::delete);
        } else {
            HolidayBalanceAdjustment adj = existing.orElseGet(HolidayBalanceAdjustment::new);
            adj.setEmployeeId(id);
            adj.setYear(year);
            adj.setDays(adjustment);
            adjustmentRepository.save(adj);
        }
        return toDetail(saved);
    }

    // ---------------------------------------------------------------- working hours (decision 036)

    @GetMapping("/{id}/working-hours")
    public List<WorkingHoursResponse> listWorkingHours(@PathVariable Long id) {
        findEmployee(id);
        return workingHoursRepository.findByEmployeeIdOrderByStartDateDesc(id).stream()
                .map(EmployeeController::toResponse)
                .toList();
    }

    @PostMapping("/{id}/working-hours")
    public ResponseEntity<WorkingHoursResponse> addWorkingHours(@PathVariable Long id,
                                                                @RequestBody WorkingHoursRequest request) {
        findEmployee(id);
        if (request.startDate() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Data de início é obrigatória");
        }
        if (request.weeklyHours() == null
                || request.weeklyHours() < MIN_WEEKLY_HOURS
                || request.weeklyHours() > ShiftTemplates.STANDARD_WEEKLY_HOURS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Horas semanais devem estar entre %d e %d".formatted(MIN_WEEKLY_HOURS, ShiftTemplates.STANDARD_WEEKLY_HOURS));
        }
        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A data de fim é anterior à de início");
        }
        LocalDate newEnd = request.endDate() != null ? request.endDate() : LocalDate.MAX;
        boolean overlaps = workingHoursRepository.findByEmployeeIdOrderByStartDateDesc(id).stream()
                .anyMatch(w -> {
                    LocalDate end = w.getEndDate() != null ? w.getEndDate() : LocalDate.MAX;
                    return !w.getStartDate().isAfter(newEnd) && !request.startDate().isAfter(end);
                });
        if (overlaps) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Este período sobrepõe-se a outro horário reduzido do mesmo funcionário");
        }
        WorkingHours w = new WorkingHours();
        w.setEmployeeId(id);
        w.setStartDate(request.startDate());
        w.setEndDate(request.endDate());
        w.setWeeklyHours(request.weeklyHours());
        w.setNote(request.note() != null && !request.note().isBlank() ? request.note().trim() : null);
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(workingHoursRepository.save(w)));
    }

    @DeleteMapping("/{id}/working-hours/{periodId}")
    public ResponseEntity<Void> deleteWorkingHours(@PathVariable Long id, @PathVariable Long periodId) {
        WorkingHours w = workingHoursRepository.findById(periodId)
                .filter(p -> p.getEmployeeId().equals(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Working-hours period %d not found".formatted(periodId)));
        workingHoursRepository.delete(w);
        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------------- fixed schedule (decision 040)

    static final LocalTime OPENING_TIME = LocalTime.of(8, 0);
    static final LocalTime CLOSING_TIME = LocalTime.of(22, 0);
    static final int MIN_FIXED_SHIFT_MINUTES = 4 * 60;
    static final int MAX_FIXED_SHIFT_MINUTES = 8 * 60;

    @GetMapping("/{id}/fixed-schedule")
    public List<FixedScheduleResponse> listFixedSchedule(@PathVariable Long id) {
        findEmployee(id);
        return fixedScheduleRepository.findByEmployeeIdOrderByStartDateDesc(id).stream()
                .map(EmployeeController::toResponse)
                .toList();
    }

    @PostMapping("/{id}/fixed-schedule")
    public ResponseEntity<FixedScheduleResponse> addFixedSchedule(@PathVariable Long id,
                                                                  @RequestBody FixedScheduleRequest request) {
        findEmployee(id);
        if (request.startDate() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Data de início é obrigatória");
        }
        LocalTime start = parseTime(request.startTime());
        LocalTime end = parseTime(request.endTime());
        if (start.isBefore(OPENING_TIME) || end.isAfter(CLOSING_TIME)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "O horário tem de caber entre as 08:00 e as 22:00");
        }
        long minutes = Duration.between(start, end).toMinutes();
        if (minutes < MIN_FIXED_SHIFT_MINUTES || minutes > MAX_FIXED_SHIFT_MINUTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "O turno fixo deve ter entre 4 e 8 horas");
        }
        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A data de fim é anterior à de início");
        }
        LocalDate newEnd = request.endDate() != null ? request.endDate() : LocalDate.MAX;
        boolean overlaps = fixedScheduleRepository.findByEmployeeIdOrderByStartDateDesc(id).stream()
                .anyMatch(f -> {
                    LocalDate fEnd = f.getEndDate() != null ? f.getEndDate() : LocalDate.MAX;
                    return !f.getStartDate().isAfter(newEnd) && !request.startDate().isAfter(fEnd);
                });
        if (overlaps) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Este período sobrepõe-se a outro horário fixo do mesmo funcionário");
        }
        FixedSchedule f = new FixedSchedule();
        f.setEmployeeId(id);
        f.setStartDate(request.startDate());
        f.setEndDate(request.endDate());
        f.setStartTime(start.toString());
        f.setEndTime(end.toString());
        f.setNote(request.note() != null && !request.note().isBlank() ? request.note().trim() : null);
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(fixedScheduleRepository.save(f)));
    }

    @DeleteMapping("/{id}/fixed-schedule/{periodId}")
    public ResponseEntity<Void> deleteFixedSchedule(@PathVariable Long id, @PathVariable Long periodId) {
        FixedSchedule f = fixedScheduleRepository.findById(periodId)
                .filter(p -> p.getEmployeeId().equals(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Fixed-schedule period %d not found".formatted(periodId)));
        fixedScheduleRepository.delete(f);
        return ResponseEntity.noContent().build();
    }

    private static LocalTime parseTime(String value) {
        try {
            return LocalTime.parse(value == null ? "" : value.trim());
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hora inválida (use HH:MM)");
        }
    }

    /** Fixed weekday shift of everyone with a period covering the date, as 'HH:MM-HH:MM'. */
    private Map<Long, String> fixedShiftsOn(LocalDate date) {
        Map<Long, String> shifts = new HashMap<>();
        for (FixedSchedule f : fixedScheduleRepository.findAll()) {
            boolean covers = !date.isBefore(f.getStartDate())
                    && (f.getEndDate() == null || !date.isAfter(f.getEndDate()));
            if (covers) shifts.put(f.getEmployeeId(), f.getStartTime() + "-" + f.getEndTime());
        }
        return shifts;
    }

    // ---------------------------------------------------------------- helpers

    private Employee findEmployee(Long id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Employee %d not found".formatted(id)));
    }

    private EmployeeDetailDto toDetail(Employee emp) {
        int year = LocalDate.now().getYear();
        return toDetail(emp,
                computeHolidaysUsed(year).getOrDefault(emp.getId(), 0),
                adjustmentRepository.findByEmployeeIdAndYear(emp.getId(), year).map(HolidayBalanceAdjustment::getDays).orElse(0),
                weeklyHoursOn(LocalDate.now()).getOrDefault(emp.getId(), ShiftTemplates.STANDARD_WEEKLY_HOURS),
                fixedShiftsOn(LocalDate.now()).get(emp.getId()));
    }

    private Map<Long, Integer> adjustmentsFor(int year) {
        return adjustmentRepository.findByYear(year).stream()
                .collect(Collectors.toMap(HolidayBalanceAdjustment::getEmployeeId, HolidayBalanceAdjustment::getDays, (a, b) -> a));
    }

    /** Weekly hours of everyone with a reduced-hours period covering the date. */
    private Map<Long, Integer> weeklyHoursOn(LocalDate date) {
        return workingHoursRepository.findActiveOn(date).stream()
                .collect(Collectors.toMap(WorkingHours::getEmployeeId, WorkingHours::getWeeklyHours, (a, b) -> a));
    }

    /**
     * Férias days used in the year, in WORKING days as the law counts them (Código do Trabalho,
     * art. 238: 22 dias úteis = Monday–Friday, excluding public holidays). Weekends and holidays
     * inside a férias period cost nothing. Supersedes decision 022's calendar-day count — see 037.
     */
    private Map<Long, Integer> computeHolidaysUsed(int year) {
        LocalDate yearStart = LocalDate.of(year, 1, 1);
        LocalDate yearEnd   = LocalDate.of(year, 12, 31);
        holidayGeneratorService.ensureGenerated(year);
        Set<LocalDate> publicHolidays = holidayRepository.findBetween(yearStart, yearEnd).stream()
                .map(PublicHoliday::getDate)
                .collect(Collectors.toSet());
        List<EmployeeAbsence> ferias = absenceRepository.findByTypeAndDateRange(
                AbsenceType.FERIAS, yearStart, yearEnd);

        Map<Long, Integer> used = new HashMap<>();
        for (EmployeeAbsence absence : ferias) {
            LocalDate from = absence.getStartDate().isBefore(yearStart) ? yearStart : absence.getStartDate();
            LocalDate to   = absence.getEndDate().isAfter(yearEnd) ? yearEnd : absence.getEndDate();
            int days = 0;
            for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                boolean weekend = d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY;
                if (!weekend && !publicHolidays.contains(d)) days++;
            }
            if (days > 0) used.merge(absence.getEmployeeId(), days, Integer::sum);
        }
        return used;
    }

    /** Remaining is no longer clamped at 0: a negative balance (overdrawn) is real information. */
    private EmployeeDetailDto toDetail(Employee emp, int holidaysUsed, int adjustment, int weeklyHours,
                                       String fixedShift) {
        int remaining = HOLIDAY_ENTITLEMENT + adjustment - holidaysUsed;
        return new EmployeeDetailDto(
                emp.getId(),
                emp.getName(),
                emp.getRole().name(),
                emp.getPhone(),
                emp.getEmail(),
                emp.getNotes(),
                emp.getBirthday() != null ? emp.getBirthday().toString() : null,
                holidaysUsed,
                remaining,
                weeklyHours,
                fixedShift);
    }

    private static FixedScheduleResponse toResponse(FixedSchedule f) {
        return new FixedScheduleResponse(f.getId(), f.getEmployeeId(), f.getStartDate(), f.getEndDate(),
                f.getStartTime(), f.getEndTime(), f.getNote());
    }

    private static WorkingHoursResponse toResponse(WorkingHours w) {
        return new WorkingHoursResponse(w.getId(), w.getEmployeeId(), w.getStartDate(), w.getEndDate(),
                w.getWeeklyHours(), w.getNote());
    }
}
