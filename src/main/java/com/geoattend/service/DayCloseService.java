package com.geoattend.service;

import com.geoattend.model.Attendance;
import com.geoattend.model.LeaveRequest;
import com.geoattend.model.Location;
import com.geoattend.model.User;
import com.geoattend.model.enums.AccountStatus;
import com.geoattend.model.enums.AttendanceStatus;
import com.geoattend.model.enums.Role;
import com.geoattend.repository.AttendanceRepository;
import com.geoattend.repository.LeaveRequestRepository;
import com.geoattend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * End-of-day processing: closes forgotten check-outs and records ABSENT / ON_LEAVE
 * for employees who never checked in on a scheduled working day.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DayCloseService {

    private final AttendanceRepository attendanceRepository;
    private final UserRepository userRepository;
    private final LeaveRequestRepository leaveRepository;
    private final WorkCalendar calendar;
    private final Clock clock;

    public record Result(LocalDate date, int autoCheckedOut, int markedAbsent, int markedOnLeave) {
    }

    @Scheduled(cron = "${app.attendance.close-day-cron}", zone = "${app.timezone}")
    public void scheduledClose() {
        Result r = closeDay(LocalDate.now(clock));
        log.info("Day closed: {}", r);
    }

    @Transactional
    public Result closeDay(LocalDate date) {
        LocalDateTime now = LocalDateTime.now(clock);

        int closed = 0;
        for (Attendance a : attendanceRepository.findOpenUpTo(date)) {
            Location loc = a.getLocation();
            LocalDateTime end = loc == null ? a.getCheckInTime() : a.getWorkDate().atTime(loc.getWorkEnd());
            if (end.isBefore(a.getCheckInTime())) {
                end = a.getCheckInTime();
            }
            if (end.isAfter(now)) {
                end = now;
            }
            a.setCheckOutTime(end);
            a.setAutoCheckedOut(true);
            a.setWorkedMinutes((int) Duration.between(a.getCheckInTime(), end).toMinutes());
            closed++;
        }

        boolean holiday = calendar.holidayName(date) != null;
        Set<String> recorded = attendanceRepository.findByWorkDate(date).stream()
                .map(a -> a.getUser().getId()).collect(Collectors.toSet());
        Set<String> onLeave = leaveRepository.findApprovedOn(date).stream()
                .map(LeaveRequest::getUser).map(User::getId).collect(Collectors.toSet());

        int absent = 0, leave = 0;
        for (User u : userRepository.findByStatusWithLocation(AccountStatus.ACTIVE)) {
            boolean joinedLater = u.getCreatedAt() != null && u.getCreatedAt().toLocalDate().isAfter(date);
            if (u.getRole() == Role.ADMIN || recorded.contains(u.getId()) || joinedLater
                    || holiday || !calendar.isScheduledDay(u, date)) {
                continue;
            }
            boolean isLeave = onLeave.contains(u.getId());
            attendanceRepository.save(Attendance.builder()
                    .user(u)
                    .location(u.getAssignedLocation())
                    .workDate(date)
                    .status(isLeave ? AttendanceStatus.ON_LEAVE : AttendanceStatus.ABSENT)
                    .build());
            if (isLeave) {
                leave++;
            } else {
                absent++;
            }
        }
        return new Result(date, closed, absent, leave);
    }
}
