package com.geoattend.service;

import com.geoattend.model.Holiday;
import com.geoattend.model.Location;
import com.geoattend.model.User;
import com.geoattend.repository.HolidayRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Decides which days an employee is expected at work. */
@Component
@RequiredArgsConstructor
public class WorkCalendar {

    /** Used when an employee has no assigned office. */
    public static final Set<DayOfWeek> DEFAULT_WORK_DAYS = EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);

    private final HolidayRepository holidayRepository;

    public Set<DayOfWeek> workDays(User user) {
        Location loc = user.getAssignedLocation();
        return loc != null ? loc.workDaySet() : DEFAULT_WORK_DAYS;
    }

    public boolean isScheduledDay(User user, LocalDate date) {
        return workDays(user).contains(date.getDayOfWeek());
    }

    public Map<LocalDate, String> holidays(LocalDate from, LocalDate to) {
        return holidayRepository.findByDateBetweenOrderByDate(from, to).stream()
                .collect(Collectors.toMap(Holiday::getDate, Holiday::getName, (a, b) -> a));
    }

    public String holidayName(LocalDate date) {
        return holidayRepository.findByDate(date).map(Holiday::getName).orElse(null);
    }
}
