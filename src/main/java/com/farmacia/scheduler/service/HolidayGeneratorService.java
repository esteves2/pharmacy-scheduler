package com.farmacia.scheduler.service;

import com.farmacia.scheduler.holiday.HolidayCalendar;
import com.farmacia.scheduler.holiday.HolidayDate;
import com.farmacia.scheduler.model.PublicHoliday;
import com.farmacia.scheduler.repository.HolidayRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
public class HolidayGeneratorService {

    private final HolidayRepository holidayRepository;

    public HolidayGeneratorService(HolidayRepository holidayRepository) {
        this.holidayRepository = holidayRepository;
    }

    @Transactional
    public void ensureGenerated(int year) {
        LocalDate start = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year, 12, 31);

        if (holidayRepository.existsByDateBetween(start, end)) {
            return;
        }

        for (HolidayDate h : HolidayCalendar.forYear(year)) {
            PublicHoliday entity = new PublicHoliday();
            entity.setDate(h.date());
            entity.setName(h.name());
            // Christmas is closed by default (Martim, Dec 2026); editable on the Feriados page.
            entity.setClosed(h.date().getMonthValue() == 12 && h.date().getDayOfMonth() == 25);
            holidayRepository.save(entity);
        }
    }
}