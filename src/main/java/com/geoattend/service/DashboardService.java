package com.geoattend.service;

import com.geoattend.dto.response.AttendanceResponse;
import com.geoattend.dto.response.AttemptResponse;
import com.geoattend.dto.response.DashboardResponse;
import com.geoattend.dto.response.DashboardResponse.BoardEntry;
import com.geoattend.dto.response.DashboardResponse.DayStat;
import com.geoattend.dto.response.LocationResponse;
import com.geoattend.model.Attendance;
import com.geoattend.model.LeaveRequest;
import com.geoattend.model.User;
import com.geoattend.model.enums.AccountStatus;
import com.geoattend.model.enums.AttendanceStatus;
import com.geoattend.model.enums.LeaveStatus;
import com.geoattend.model.enums.Role;
import com.geoattend.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final int TREND_DAYS = 14;

    private final AttendanceRepository attendanceRepository;
    private final AttendanceAttemptRepository attemptRepository;
    private final UserRepository userRepository;
    private final LeaveRequestRepository leaveRepository;
    private final LocationRepository locationRepository;
    private final WorkCalendar calendar;
    private final Clock clock;

    @Transactional(readOnly = true)
    public DashboardResponse dashboard() {
        LocalDate today = LocalDate.now(clock);
        boolean holiday = calendar.holidayName(today) != null;
        Map<String, Attendance> records = attendanceRepository.findByWorkDate(today).stream()
                .collect(Collectors.toMap(a -> a.getUser().getId(), Function.identity(), (a, b) -> a));
        Set<String> onLeave = leaveRepository.findApprovedOn(today).stream()
                .map(LeaveRequest::getUser).map(User::getId).collect(Collectors.toSet());

        List<BoardEntry> board = new ArrayList<>();
        int expected = 0, checkedIn = 0, currentlyIn = 0, late = 0, notYet = 0, leave = 0;

        for (User u : userRepository.findByStatusWithLocation(AccountStatus.ACTIVE)) {
            if (u.getRole() == Role.ADMIN && !records.containsKey(u.getId())) {
                continue;
            }
            Attendance a = records.get(u.getId());
            boolean scheduled = !holiday && calendar.isScheduledDay(u, today);
            String state;
            if (a != null && a.getCheckInTime() != null) {
                state = a.getCheckOutTime() == null ? "IN" : "OUT";
                checkedIn++;
                if (a.getCheckOutTime() == null) {
                    currentlyIn++;
                }
                if (a.getStatus() == AttendanceStatus.LATE) {
                    late++;
                }
            } else if (onLeave.contains(u.getId()) || (a != null && a.getStatus() == AttendanceStatus.ON_LEAVE)) {
                state = "ON_LEAVE";
                leave++;
            } else if (scheduled) {
                state = "NOT_IN";
                notYet++;
            } else {
                state = "OFF";
            }
            if (scheduled && !"ON_LEAVE".equals(state)) {
                expected++;
            }
            board.add(new BoardEntry(u.getId(), u.getFullName(), u.getEmployeeCode(), u.getDepartment(),
                    a != null && a.getLocation() != null ? a.getLocation().getName()
                            : u.getAssignedLocation() != null ? u.getAssignedLocation().getName() : null,
                    state,
                    a != null && a.getStatus() == AttendanceStatus.LATE,
                    a == null ? 0 : a.getLateMinutes(),
                    a == null ? null : a.getCheckInTime(),
                    a == null ? null : a.getCheckOutTime(),
                    a == null ? null : a.getCheckInLat(),
                    a == null ? null : a.getCheckInLng(),
                    a == null || a.getCheckInDistance() == null ? null : (double) Math.round(a.getCheckInDistance())));
        }

        board.sort(Comparator.comparingInt((BoardEntry b) -> stateOrder(b.state()))
                .thenComparing(BoardEntry::fullName, String.CASE_INSENSITIVE_ORDER));

        return new DashboardResponse(today, expected, checkedIn, currentlyIn, late, notYet, leave,
                leaveRepository.countByStatus(LeaveStatus.PENDING),
                userRepository.countByStatus(AccountStatus.PENDING),
                attemptRepository.countBySuccessFalseAndCreatedAtAfter(today.atStartOfDay()),
                trend(today), board,
                locationRepository.findAllByOrderByName().stream().map(LocationResponse::from).toList());
    }

    private List<DayStat> trend(LocalDate today) {
        LocalDate from = today.minusDays(TREND_DAYS - 1);
        Map<LocalDate, List<Attendance>> byDay = attendanceRepository.report(from, today, "", "").stream()
                .collect(Collectors.groupingBy(Attendance::getWorkDate));
        List<DayStat> out = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) {
            List<Attendance> list = byDay.getOrDefault(d, List.of());
            int present = 0, late = 0, absent = 0, leave = 0;
            for (Attendance a : list) {
                switch (a.getStatus()) {
                    case PRESENT -> present++;
                    case LATE -> { present++; late++; }
                    case ABSENT -> absent++;
                    case ON_LEAVE -> leave++;
                }
            }
            out.add(new DayStat(d, present, late, absent, leave));
        }
        return out;
    }

    private static int stateOrder(String s) {
        return switch (s) {
            case "IN" -> 0;
            case "NOT_IN" -> 1;
            case "OUT" -> 2;
            case "ON_LEAVE" -> 3;
            default -> 4;
        };
    }

    // ---------------------------------------------------------------- reports

    @Transactional(readOnly = true)
    public List<AttendanceResponse> report(LocalDate from, LocalDate to, String userId, String locationId) {
        if (from.isAfter(to)) {
            throw com.geoattend.exception.ApiException.badRequest("'from' must be before 'to'");
        }
        if (from.plusDays(400).isBefore(to)) {
            throw com.geoattend.exception.ApiException.badRequest("Date range is too large (max ~13 months)");
        }
        return attendanceRepository.report(from, to, nz(userId), nz(locationId)).stream()
                .map(AttendanceResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public String reportCsv(LocalDate from, LocalDate to, String userId, String locationId) {
        DateTimeFormatter t = DateTimeFormatter.ofPattern("HH:mm");
        StringBuilder sb = new StringBuilder("\uFEFF"); // BOM so Excel opens UTF-8 correctly
        sb.append("Date,Employee No,Name,Department,Office,Status,Check-in,Check-out,Late (min),Worked (h),Distance at check-in (m),Auto check-out,Notes\r\n");
        for (AttendanceResponse a : report(from, to, userId, locationId)) {
            sb.append(String.join(",",
                    csv(a.workDate().toString()),
                    csv(a.employeeCode()),
                    csv(a.userFullName()),
                    csv(a.department()),
                    csv(a.locationName()),
                    csv(a.status()),
                    csv(a.checkInTime() == null ? "" : a.checkInTime().format(t)),
                    csv(a.checkOutTime() == null ? "" : a.checkOutTime().format(t)),
                    csv(String.valueOf(a.lateMinutes())),
                    csv(a.workedMinutes() == null ? "" : String.format(Locale.ROOT, "%.2f", a.workedMinutes() / 60.0)),
                    csv(a.checkInDistance() == null ? "" : String.valueOf(Math.round(a.checkInDistance()))),
                    csv(a.autoCheckedOut() ? "yes" : ""),
                    csv(a.notes())
            )).append("\r\n");
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public List<AttemptResponse> attempts(int days, boolean onlyFailed, String userId) {
        int d = Math.max(1, Math.min(days, 90));
        return attemptRepository.search(LocalDate.now(clock).minusDays(d - 1L).atStartOfDay(), onlyFailed, nz(userId),
                PageRequest.of(0, 500)).stream().map(AttemptResponse::from).toList();
    }

    private static String nz(String s) {
        return s == null ? "" : s.trim();
    }

    /** Quotes a CSV cell and neutralises spreadsheet formula injection. */
    private static String csv(String v) {
        if (v == null) {
            return "";
        }
        String s = v;
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}
