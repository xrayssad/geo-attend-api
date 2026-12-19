package com.geoattend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.geoattend.dto.request.CheckInRequest;
import com.geoattend.dto.request.LeaveCreateRequest;
import com.geoattend.dto.request.LeaveReviewRequest;
import com.geoattend.dto.response.AttendanceResponse;
import com.geoattend.dto.response.AttendanceSummaryResponse;
import com.geoattend.exception.ApiException;
import com.geoattend.exception.AttendanceRejectedException;
import com.geoattend.model.Location;
import com.geoattend.model.User;
import com.geoattend.model.enums.*;
import com.geoattend.repository.*;
import com.geoattend.security.JwtTokenProvider;
import com.geoattend.service.AttendanceService;
import com.geoattend.service.DayCloseService;
import com.geoattend.service.LeaveService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.*;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AttendanceFlowTest {

    static final ZoneId ZONE = ZoneId.of("Africa/Dar_es_Salaam");
    /** Monday 14 December 2026. */
    static final LocalDate MONDAY = LocalDate.of(2026, 12, 14);
    static final double OFFICE_LAT = -6.7924, OFFICE_LNG = 39.2083;
    static final String DEVICE = "device-A";

    @TestConfiguration
    static class ClockOverride {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(MONDAY.atTime(7, 55), ZONE);
        }
    }

    @Autowired MutableClock clock;
    @Autowired AttendanceService attendanceService;
    @Autowired DayCloseService dayCloseService;
    @Autowired LeaveService leaveService;
    @Autowired UserRepository userRepository;
    @Autowired LocationRepository locationRepository;
    @Autowired AttendanceRepository attendanceRepository;
    @Autowired AttendanceAttemptRepository attemptRepository;
    @Autowired LeaveRequestRepository leaveRepository;
    @Autowired TaskRepository taskRepository;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtTokenProvider jwt;
    @Autowired MockMvc mvc;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired com.geoattend.config.AppProperties props;

    Location office;
    User employee;

    @BeforeEach
    void setUp() {
        attemptRepository.deleteAll();
        attendanceRepository.deleteAll();
        leaveRepository.deleteAll();
        taskRepository.deleteAll();
        userRepository.findAll().stream().filter(u -> u.getRole() != Role.ADMIN).forEach(userRepository::delete);
        locationRepository.deleteAll();

        clock.set(MONDAY.atTime(7, 55));
        office = locationRepository.save(Location.builder()
                .name("HQ Posta").latitude(OFFICE_LAT).longitude(OFFICE_LNG).radius(100.0).active(true)
                .workStart(LocalTime.of(8, 0)).workEnd(LocalTime.of(17, 0)).graceMinutes(15)
                .workDays("MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY").requireCheckoutInside(false)
                .build());
        employee = newUser("asha@test.local", "EMP-1", AccountStatus.ACTIVE, Role.EMPLOYEE);
        employee.setAssignedLocation(office);
        employee = userRepository.save(employee);
    }

    /** Users are created "last week" so that the test Monday counts as one of their working days. */
    User newUser(String email, String code, AccountStatus status, Role role) {
        User u = userRepository.save(User.builder().fullName("Test " + code).email(email).employeeCode(code)
                .passwordHash(encoder.encode("Passw0rd!")).role(role).status(status).build());
        jdbc.update("UPDATE users SET created_at = ? WHERE id = ?", MONDAY.minusDays(7).atStartOfDay(), u.getId());
        return userRepository.findById(u.getId()).orElseThrow();
    }

    /** A fix offset north of the office by the given metres. */
    static CheckInRequest fixAt(double metresNorth, double accuracy, String device) {
        double lat = OFFICE_LAT + metresNorth / 111_195.0;
        long now = System.currentTimeMillis();
        return new CheckInRequest(lat, OFFICE_LNG, accuracy, now - 2000, now, device, null, null);
    }

    RejectReason rejection(Runnable r) {
        try {
            r.run();
        } catch (AttendanceRejectedException e) {
            return e.getReason();
        }
        throw new AssertionError("expected rejection");
    }

    // ------------------------------------------------------------------ geofence

    @Test
    void checkInInsideGeofenceOnTime() {
        AttendanceResponse a = attendanceService.checkIn(employee.getId(), fixAt(40, 15, DEVICE), "1.2.3.4", "JUnit");
        assertThat(a.status()).isEqualTo("PRESENT");
        assertThat(a.lateMinutes()).isZero();
        assertThat(a.checkInDistance()).isBetween(39.0, 41.0);
        assertThat(a.locationName()).isEqualTo("HQ Posta");
        assertThat(userRepository.findById(employee.getId()).orElseThrow().getBoundDeviceId()).isEqualTo(DEVICE);
    }

    @Test
    void checkInOutsideGeofenceIsRejectedAndAudited() {
        AttendanceRejectedException ex = null;
        try {
            attendanceService.checkIn(employee.getId(), fixAt(350, 15, DEVICE), "1.2.3.4", "JUnit");
        } catch (AttendanceRejectedException e) {
            ex = e;
        }
        assertThat(ex).isNotNull();
        assertThat(ex.getReason()).isEqualTo(RejectReason.OUTSIDE_GEOFENCE);
        assertThat(ex.getDetails()).containsEntry("radiusMeters", 100L).containsEntry("metersOutside", 250L);
        assertThat(attendanceRepository.count()).isZero();
        var attempts = attemptRepository.findAll();
        assertThat(attempts).hasSize(1);
        assertThat(attempts.get(0).isSuccess()).isFalse();
        assertThat(attempts.get(0).getReason()).isEqualTo(RejectReason.OUTSIDE_GEOFENCE);
        // device must not be bound by a failed attempt
        assertThat(userRepository.findById(employee.getId()).orElseThrow().getBoundDeviceId()).isNull();
    }

    @Test
    void lateAfterGracePeriod() {
        clock.set(MONDAY.atTime(8, 14));
        assertThat(attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null).status())
                .isEqualTo("PRESENT");

        attendanceRepository.deleteAll();
        attemptRepository.deleteAll();
        clock.set(MONDAY.atTime(8, 40));
        AttendanceResponse late = attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null);
        assertThat(late.status()).isEqualTo("LATE");
        assertThat(late.lateMinutes()).isEqualTo(40);
    }

    @Test
    void secondCheckInSameDayRejected() {
        attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null);
        assertThat(rejection(() -> attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null)))
                .isEqualTo(RejectReason.ALREADY_CHECKED_IN);
    }

    @Test
    void poorAccuracyAndStaleFixRejected() {
        assertThat(rejection(() -> attendanceService.checkIn(employee.getId(), fixAt(0, 500, DEVICE), null, null)))
                .isEqualTo(RejectReason.LOW_ACCURACY);
        long now = System.currentTimeMillis();
        var stale = new CheckInRequest(OFFICE_LAT, OFFICE_LNG, 10.0, now - 10 * 60_000, now, DEVICE, null, null);
        assertThat(rejection(() -> attendanceService.checkIn(employee.getId(), stale, null, null)))
                .isEqualTo(RejectReason.STALE_POSITION);
    }

    @Test
    void otherDeviceRejectedOnceBound() {
        employee.setBoundDeviceId("device-B");
        userRepository.save(employee);
        assertThat(rejection(() -> attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null)))
                .isEqualTo(RejectReason.DEVICE_MISMATCH);
    }

    static CheckInRequest simulatedAt(double lat, double lng) {
        long now = System.currentTimeMillis();
        return new CheckInRequest(lat, lng, 10.0, now, now, DEVICE, null, true);
    }

    @Test
    void simulatedFixRefusedOutsideDemo() {
        assertThatThrownBy(() -> attendanceService.checkIn(employee.getId(), simulatedAt(OFFICE_LAT, OFFICE_LNG), null, null))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("only accepted in the public demo");
    }

    @Test
    void demoSimulatedFixSkipsTravelCheckAndIsMarked() {
        props.getDemo().setEnabled(true);
        try {
            // the reported case: a far-away coarse fix, then a simulated fix at the (far) office a few minutes later
            assertThat(rejection(() -> attendanceService.checkIn(employee.getId(), fixAt(7_000_000, 10, DEVICE), null, null)))
                    .isEqualTo(RejectReason.OUTSIDE_GEOFENCE);
            clock.advance(Duration.ofMinutes(13));
            var in = attendanceService.checkIn(employee.getId(), simulatedAt(OFFICE_LAT, OFFICE_LNG), null, null);
            assertThat(in.notes()).isEqualTo("[Simulated GPS: demo]");
            clock.advance(Duration.ofHours(8));
            var out = attendanceService.checkOut(employee.getId(), simulatedAt(OFFICE_LAT, OFFICE_LNG), null);
            assertThat(out.notes()).isEqualTo("[Simulated GPS: demo]\n[Simulated GPS check-out: demo]");
            assertThat(attemptRepository.findAll()).anyMatch(x -> x.getMessage() != null && x.getMessage().contains("simulated GPS"));
        } finally {
            props.getDemo().setEnabled(false);
        }
    }

    @Test
    void coarseFixDoesNotCountAsTravel() {
        // an IP-based fix 400 km away with ±500 km accuracy is refused for accuracy...
        assertThat(rejection(() -> attendanceService.checkIn(employee.getId(), fixAt(400_000, 500_000, DEVICE), null, null)))
                .isEqualTo(RejectReason.LOW_ACCURACY);
        clock.advance(Duration.ofMinutes(1));
        // ...and must not make a real GPS fix at the office a minute later look like impossible travel
        assertThat(attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null).status())
                .isEqualTo("PRESENT");
    }

    @Test
    void impossibleTravelRejected() {
        // first attempt from ~30 km away (rejected as outside), then "at the office" one minute later
        assertThat(rejection(() -> attendanceService.checkIn(employee.getId(), fixAt(30_000, 10, DEVICE), null, null)))
                .isEqualTo(RejectReason.OUTSIDE_GEOFENCE);
        clock.advance(Duration.ofMinutes(1));
        assertThat(rejection(() -> attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null)))
                .isEqualTo(RejectReason.IMPOSSIBLE_TRAVEL);
        // a realistic commute (45 min) is fine
        clock.advance(Duration.ofMinutes(45));
        assertThat(attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null).status())
                .isEqualTo("LATE");
    }

    @Test
    void officeWifiRestriction() {
        office.setAllowedIps("41.59.10.0/24");
        locationRepository.save(office);
        assertThat(rejection(() -> attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), "197.250.1.1", null)))
                .isEqualTo(RejectReason.IP_NOT_ALLOWED);
        assertThat(attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), "41.59.10.20", null).status())
                .isEqualTo("PRESENT");
    }

    @Test
    void noOfficeConfigured() {
        employee.setAssignedLocation(null);
        userRepository.save(employee);
        office.setActive(false);
        locationRepository.save(office);
        assertThat(rejection(() -> attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null)))
                .isEqualTo(RejectReason.NO_OFFICE_CONFIGURED);
    }

    // ------------------------------------------------------------------ check-out

    @Test
    void checkOutRecordsWorkedTime() {
        assertThat(rejection(() -> attendanceService.checkOut(employee.getId(), fixAt(0, 10, DEVICE), null)))
                .isEqualTo(RejectReason.NOT_CHECKED_IN);
        attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null);
        clock.set(MONDAY.atTime(17, 25));
        AttendanceResponse out = attendanceService.checkOut(employee.getId(), fixAt(20, 10, DEVICE), null);
        assertThat(out.workedMinutes()).isEqualTo(9 * 60 + 30);
        assertThat(rejection(() -> attendanceService.checkOut(employee.getId(), fixAt(0, 10, DEVICE), null)))
                .isEqualTo(RejectReason.ALREADY_CHECKED_OUT);
    }

    @Test
    void checkOutInsideRequiredWhenConfigured() {
        office.setRequireCheckoutInside(true);
        locationRepository.save(office);
        attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null);
        clock.set(MONDAY.atTime(17, 5));
        assertThat(rejection(() -> attendanceService.checkOut(employee.getId(), fixAt(400, 10, DEVICE), null)))
                .isEqualTo(RejectReason.OUTSIDE_GEOFENCE);
    }

    // ------------------------------------------------------------------ end of day, leave, summary

    @Test
    void dayCloseAutoChecksOutAndMarksAbsentAndLeave() {
        User onLeave = newUser("juma@test.local", "EMP-2", AccountStatus.ACTIVE, Role.EMPLOYEE);
        User absentee = newUser("neema@test.local", "EMP-3", AccountStatus.ACTIVE, Role.EMPLOYEE);
        newUser("pending@test.local", "EMP-4", AccountStatus.PENDING, Role.EMPLOYEE);

        var leave = leaveService.create(onLeave.getId(),
                new LeaveCreateRequest(LeaveType.SICK, MONDAY, MONDAY.plusDays(1), "flu"));
        User admin = userRepository.findAll().stream().filter(u -> u.getRole() == Role.ADMIN).findFirst().orElseThrow();
        leaveService.review(admin.getId(), leave.id(), new LeaveReviewRequest(true, "get well"));

        attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null); // forgets to check out

        clock.set(MONDAY.atTime(23, 50));
        DayCloseService.Result r = dayCloseService.closeDay(MONDAY);
        assertThat(r.autoCheckedOut()).isEqualTo(1);
        assertThat(r.markedAbsent()).isEqualTo(1);
        assertThat(r.markedOnLeave()).isEqualTo(1);

        var mine = attendanceRepository.findByUserAndWorkDate(employee, MONDAY).orElseThrow();
        assertThat(mine.isAutoCheckedOut()).isTrue();
        assertThat(mine.getCheckOutTime()).isEqualTo(MONDAY.atTime(17, 0));
        assertThat(attendanceRepository.findByUserAndWorkDate(absentee, MONDAY).orElseThrow().getStatus())
                .isEqualTo(AttendanceStatus.ABSENT);
        assertThat(attendanceRepository.findByUserAndWorkDate(onLeave, MONDAY).orElseThrow().getStatus())
                .isEqualTo(AttendanceStatus.ON_LEAVE);

        // running it again must not create duplicates
        assertThat(dayCloseService.closeDay(MONDAY).markedAbsent()).isZero();
    }

    @Test
    void leaveRules() {
        leaveService.create(employee.getId(), new LeaveCreateRequest(LeaveType.ANNUAL, MONDAY.plusDays(7), MONDAY.plusDays(9), null));
        assertThatThrownBy(() -> leaveService.create(employee.getId(),
                new LeaveCreateRequest(LeaveType.ANNUAL, MONDAY.plusDays(9), MONDAY.plusDays(10), null)))
                .isInstanceOf(ApiException.class).hasMessageContaining("overlaps");
        assertThatThrownBy(() -> leaveService.create(employee.getId(),
                new LeaveCreateRequest(LeaveType.ANNUAL, MONDAY.plusDays(5), MONDAY.plusDays(4), null)))
                .isInstanceOf(ApiException.class);
        var own = leaveService.mine(employee.getId()).get(0);
        assertThatThrownBy(() -> leaveService.review(employee.getId(), own.id(), new LeaveReviewRequest(true, null)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void monthlySummary() {
        // Mon on time, Tue late, Wed absent; summary read on Thursday morning
        attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null);
        clock.set(MONDAY.plusDays(1).atTime(8, 30));
        attendanceService.checkIn(employee.getId(), fixAt(0, 10, DEVICE), null, null);
        clock.set(MONDAY.plusDays(3).atTime(7, 0));
        AttendanceSummaryResponse s = attendanceService.summary(employee.getId(), MONDAY, MONDAY.plusDays(3));
        assertThat(s.present()).isEqualTo(2);
        assertThat(s.late()).isEqualTo(1);
        assertThat(s.absent()).isEqualTo(1);
        assertThat(s.workingDays()).isEqualTo(4);
        assertThat(s.punctualityRate()).isEqualTo(50);
        assertThat(s.currentStreak()).isZero(); // Wednesday was missed
    }

    // ------------------------------------------------------------------ HTTP layer & security

    String tokenFor(User u) {
        return "Bearer " + jwt.generateToken(u.getId(), u.getEmail(), u.getRole().name()).token();
    }

    @Test
    void httpCheckInOutsideReturns422WithDetails() throws Exception {
        mvc.perform(post("/api/attendance/check-in")
                        .header("Authorization", tokenFor(employee))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(fixAt(1500, 10, DEVICE))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("OUTSIDE_GEOFENCE"))
                .andExpect(jsonPath("$.details.locationName").value("HQ Posta"));
    }

    @Test
    void employeeCannotUseAdminApiAndAnonymousIs401() throws Exception {
        mvc.perform(get("/api/admin/dashboard").header("Authorization", tokenFor(employee)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/attendance/today")).andExpect(status().isUnauthorized());
        User manager = newUser("boss@test.local", "MGR-1", AccountStatus.ACTIVE, Role.MANAGER);
        mvc.perform(get("/api/admin/dashboard").header("Authorization", tokenFor(manager)))
                .andExpect(status().isOk());
        // managers still cannot manage people
        mvc.perform(post("/api/admin/users").header("Authorization", tokenFor(manager))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        // and employees cannot touch offices
        mvc.perform(post("/api/admin/locations").header("Authorization", tokenFor(employee))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerCanPlaceMoveAndRemoveOffices() throws Exception {
        User manager = newUser("boss@test.local", "MGR-1", AccountStatus.ACTIVE, Role.MANAGER);
        String token = tokenFor(manager);
        Map<String, Object> body = new java.util.HashMap<>(Map.of(
                "name", "Branch Arusha", "latitude", -3.3869, "longitude", 36.6830, "radius", 150,
                "workStart", "08:00", "workEnd", "17:00", "graceMinutes", 10,
                "workDays", List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY")));

        String created = mvc.perform(post("/api/admin/locations").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.updatedBy").value("Test MGR-1 (Manager)"))
                .andReturn().getResponse().getContentAsString();
        String id = json.readTree(created).get("id").asText();

        body.put("latitude", -3.3700);
        body.put("radius", 250);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/admin/locations/" + id)
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(-3.37))
                .andExpect(jsonPath("$.radius").value(250.0));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/admin/locations/" + id)
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(true));
    }

    @Test
    void suspendedUserTokenStopsWorking() throws Exception {
        String token = tokenFor(employee);
        employee.setStatus(AccountStatus.SUSPENDED);
        userRepository.save(employee);
        mvc.perform(get("/api/attendance/today").header("Authorization", token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginLockoutAndPendingAccount() throws Exception {
        newUser("new@test.local", "EMP-9", AccountStatus.PENDING, Role.EMPLOYEE);
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "new@test.local", "password", "Passw0rd!"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_PENDING"));

        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("email", "asha@test.local", "password", "wrong-pass1"))))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "asha@test.local", "password", "Passw0rd!"))))
                .andExpect(status().isLocked());
        clock.advance(Duration.ofMinutes(16));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", "ASHA@test.local", "password", "Passw0rd!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.assignedLocationName").value("HQ Posta"));
    }

    @Test
    void registrationNeedsApproval() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("fullName", "Rehema Ali", "email", "rehema@test.local",
                                "employeeCode", "EMP-77", "password", "Secret123"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.user.status").value("PENDING"));
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("fullName", "X", "email", "bad", "employeeCode", "1", "password", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }
}
