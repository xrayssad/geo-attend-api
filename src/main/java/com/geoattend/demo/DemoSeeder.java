package com.geoattend.demo;

import com.geoattend.config.AppProperties;
import com.geoattend.model.*;
import com.geoattend.model.enums.*;
import com.geoattend.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Demo mode only. On every start: (re)creates the shared demo accounts with the known password,
 * unlocks them, makes sure the demo office exists, tops up ~4 weeks of sample history and
 * clears the main demo employee's attendance for today so a visitor can check in.
 */
@Slf4j
@Component
@Order(10)
@RequiredArgsConstructor
public class DemoSeeder implements ApplicationRunner {

    private final AppProperties props;
    private final UserRepository userRepository;
    private final LocationRepository locationRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveRequestRepository leaveRepository;
    private final TaskRepository taskRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!props.getDemo().isEnabled()) {
            return;
        }
        Location office = ensureOffice();
        String hash = passwordEncoder.encode(props.getDemo().getPassword());
        List<User> all = new ArrayList<>();
        List<User> employees = new ArrayList<>();
        User manager = null;
        User main = null;
        int n = 1;
        for (DemoAccounts.Account a : DemoAccounts.ALL) {
            User u = ensureUser(a, hash, n++);
            all.add(u);
            if (a.role() == Role.EMPLOYEE) employees.add(u);
            if (a.role() == Role.MANAGER) manager = u;
            if (a.key().equals(DemoAccounts.MAIN_EMPLOYEE)) main = u;
        }

        LocalDate today = LocalDate.now(clock);
        // accounts re-created on a fresh database would otherwise "join" today and hide their seeded history
        LocalDateTime joined = today.minusDays(90).atTime(9, 0);
        all.forEach(u -> userRepository.backdateCreatedAt(u.getId(), joined));
        for (int i = 0; i < employees.size(); i++) {
            topUpHistory(employees.get(i), i, office, today);
        }
        attendanceRepository.findByUserAndWorkDate(main, today).ifPresent(attendanceRepository::delete);
        ensureTasks(main, today);
        ensureLeaves(employees, manager, today);
        log.info("Demo mode: {} demo accounts ready (password shown on the login page).", DemoAccounts.ALL.size());
    }

    static String email(String key, AppProperties props) {
        return key + "@" + props.getDemo().getEmailDomain();
    }

    /** Creates the demo office, or puts it back in Dar es Salaam after visitors moved it. */
    private Location ensureOffice() {
        Location l = locationRepository.findAllByOrderByName().stream()
                .filter(x -> DemoAccounts.OFFICE_NAME.equals(x.getName()))
                .findFirst()
                .orElseGet(Location::new);
        l.setName(DemoAccounts.OFFICE_NAME);
        l.setAddress("Samora Avenue, Dar es Salaam");
        l.setLatitude(-6.8160);
        l.setLongitude(39.2894);
        l.setRadius(300.0);
        l.setActive(true);
        l.setWorkStart(LocalTime.of(8, 0));
        l.setWorkEnd(LocalTime.of(17, 0));
        l.setGraceMinutes(15);
        l.setWorkDays("MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY");
        l.setAllowedIps(null);
        l.setRequireCheckoutInside(false);
        l.setUpdatedBy("Demo reset");
        l.setUpdatedAt(LocalDateTime.now(clock));
        return locationRepository.save(l);
    }

    private User ensureUser(DemoAccounts.Account a, String hash, int n) {
        String email = email(a.key(), props);
        User u = userRepository.findByEmailIgnoreCase(email).orElseGet(User::new);
        u.setEmail(email);
        u.setFullName(a.fullName());
        u.setRole(a.role());
        u.setDepartment(a.department());
        u.setJobTitle(a.jobTitle());
        if (u.getEmployeeCode() == null) u.setEmployeeCode(String.format("DEMO-%03d", n));
        u.setPasswordHash(hash);
        u.setStatus(AccountStatus.ACTIVE);
        u.setFailedLoginAttempts(0);
        u.setLockedUntil(null);
        u.setBoundDeviceId(null);
        u.setAssignedLocation(null);
        return userRepository.save(u);
    }

    /** Fills missing working days of the last 4 weeks (not today) with believable records. */
    private void topUpHistory(User u, int seed, Location office, LocalDate today) {
        LocalDate from = today.minusDays(28);
        var existing = attendanceRepository.findByUserAndWorkDateBetweenOrderByWorkDateDesc(u, from, today.minusDays(1))
                .stream().map(Attendance::getWorkDate).toList();
        for (LocalDate d = from; d.isBefore(today); d = d.plusDays(1)) {
            if (!office.isWorkDay(d.getDayOfWeek()) || existing.contains(d)) continue;
            int r = Math.floorMod((d.toEpochDay() * 31 + seed * 17) * 2654435761L, 100);
            Attendance.AttendanceBuilder b = Attendance.builder().user(u).workDate(d).location(office);
            if (r < 6) {
                b.status(AttendanceStatus.ABSENT);
            } else {
                int late = r < 22 ? 16 + r : 0;
                int earlyBy = late > 0 ? 0 : r % 14;
                LocalDateTime in = d.atTime(office.getWorkStart()).plusMinutes(late - earlyBy);
                LocalDateTime out = d.atTime(office.getWorkEnd()).plusMinutes(r % 40 - 10);
                double dLat = ((r % 9) - 4) * 0.00025, dLng = ((r % 7) - 3) * 0.00025;
                b.status(late > 0 ? AttendanceStatus.LATE : AttendanceStatus.PRESENT)
                        .lateMinutes(late)
                        .checkInTime(in).checkOutTime(out)
                        .checkInLat(office.getLatitude() + dLat).checkInLng(office.getLongitude() + dLng)
                        .checkOutLat(office.getLatitude() - dLng).checkOutLng(office.getLongitude() + dLat)
                        .checkInAccuracy(8.0 + r % 20).checkOutAccuracy(10.0 + r % 15)
                        .checkInDistance(30.0 + r * 1.7).checkOutDistance(25.0 + r * 1.3)
                        .workedMinutes((int) Duration.between(in, out).toMinutes())
                        .deviceId("demo-device-" + seed)
                        .ipAddress("196.41.32." + (10 + seed));
            }
            attendanceRepository.save(b.build());
        }
    }

    private void ensureTasks(User u, LocalDate today) {
        if (!taskRepository.findByUserAndTaskDateBetweenOrderByTaskDateDescCreatedAtDesc(u, today, today).isEmpty()) return;
        taskRepository.save(Task.builder().user(u).taskDate(today).status(TaskStatus.COMPLETED)
                .completedAt(LocalDateTime.now(clock)).content("Stand-up meeting with the team").build());
        taskRepository.save(Task.builder().user(u).taskDate(today).status(TaskStatus.PENDING)
                .content("Fix the payroll export bug").build());
        taskRepository.save(Task.builder().user(u).taskDate(today).status(TaskStatus.PENDING)
                .content("Review pull requests").build());
    }

    private void ensureLeaves(List<User> employees, User manager, LocalDate today) {
        if (leaveRepository.countByStatus(LeaveStatus.PENDING) == 0) {
            LocalDate start = today.plusWeeks(1).with(DayOfWeek.MONDAY);
            leaveRepository.save(LeaveRequest.builder().user(employees.get(1)).type(LeaveType.ANNUAL)
                    .startDate(start).endDate(start.plusDays(4)).status(LeaveStatus.PENDING)
                    .reason("Family visit in Arusha").build());
            leaveRepository.save(LeaveRequest.builder().user(employees.get(3)).type(LeaveType.SICK)
                    .startDate(today.plusDays(1)).endDate(today.plusDays(2)).status(LeaveStatus.PENDING)
                    .reason("Doctor's appointment").build());
        }
        User main = employees.get(0);
        if (leaveRepository.findByUserOrderByStartDateDesc(main).isEmpty()) {
            LocalDate s = today.minusWeeks(6).with(DayOfWeek.MONDAY);
            leaveRepository.save(LeaveRequest.builder().user(main).type(LeaveType.ANNUAL)
                    .startDate(s).endDate(s.plusDays(2)).status(LeaveStatus.APPROVED)
                    .reason("Graduation ceremony").reviewedBy(manager).reviewNote("Congratulations!")
                    .reviewedAt(s.minusDays(7).atTime(10, 30)).build());
        }
    }
}
