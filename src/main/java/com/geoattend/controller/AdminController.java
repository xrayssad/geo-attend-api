package com.geoattend.controller;

import com.geoattend.dto.request.*;
import com.geoattend.dto.response.*;
import com.geoattend.exception.ApiException;
import com.geoattend.model.enums.AccountStatus;
import com.geoattend.model.enums.LeaveStatus;
import com.geoattend.security.CurrentUser;
import com.geoattend.service.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Administration API. The whole /api/admin path requires ADMIN or MANAGER;
 * changes to people, offices and holidays additionally require ADMIN.
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final DashboardService dashboardService;
    private final UserService userService;
    private final LocationService locationService;
    private final LeaveService leaveService;
    private final HolidayService holidayService;
    private final DayCloseService dayCloseService;
    private final Clock clock;

    // ---------------------------------------------------------------- dashboard & reports

    @GetMapping("/dashboard")
    public DashboardResponse dashboard() {
        return dashboardService.dashboard();
    }

    @GetMapping("/attendance")
    public List<AttendanceResponse> report(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String locationId) {
        return dashboardService.report(from, to, userId, locationId);
    }

    @GetMapping("/attendance/export")
    public ResponseEntity<byte[]> export(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String locationId) {
        byte[] body = dashboardService.reportCsv(from, to, userId, locationId).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"attendance_" + from + "_" + to + ".csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(body);
    }

    @GetMapping("/attempts")
    public List<AttemptResponse> attempts(@RequestParam(defaultValue = "7") int days,
                                          @RequestParam(defaultValue = "true") boolean onlyFailed,
                                          @RequestParam(required = false) String userId) {
        return dashboardService.attempts(days, onlyFailed, userId);
    }

    /** Re-run end-of-day processing for a past date (the scheduler does this nightly). */
    @PostMapping("/attendance/close-day")
    @PreAuthorize("hasRole('ADMIN')")
    public DayCloseService.Result closeDay(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        if (!date.isBefore(LocalDate.now(clock))) {
            throw ApiException.badRequest("Only past days can be closed manually");
        }
        return dayCloseService.closeDay(date);
    }

    // ---------------------------------------------------------------- users

    @GetMapping("/users")
    public List<UserResponse> users(@RequestParam(required = false) String q,
                                    @RequestParam(required = false) AccountStatus status) {
        return userService.search(q, status);
    }

    @PostMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.create(request));
    }

    @PutMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse updateUser(@PathVariable String id, @Valid @RequestBody UpdateUserRequest request) {
        return userService.update(CurrentUser.id(), id, request);
    }

    @PostMapping("/users/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse approve(@PathVariable String id) {
        return userService.approve(id);
    }

    @PostMapping("/users/{id}/reset-device")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse resetDevice(@PathVariable String id) {
        return userService.resetDevice(id);
    }

    @PostMapping("/users/{id}/reset-password")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> resetPassword(@PathVariable String id, @Valid @RequestBody ResetPasswordRequest request) {
        userService.resetPassword(id, request);
        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------------- offices

    @GetMapping("/locations")
    public List<LocationResponse> locations() {
        return locationService.all();
    }

    // offices: admins and managers both place and maintain geofences
    @PostMapping("/locations")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<LocationResponse> createLocation(@Valid @RequestBody LocationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(locationService.create(CurrentUser.id(), request));
    }

    @PutMapping("/locations/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public LocationResponse updateLocation(@PathVariable String id, @Valid @RequestBody LocationRequest request) {
        return locationService.update(CurrentUser.id(), id, request);
    }

    @DeleteMapping("/locations/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public Map<String, Object> deleteLocation(@PathVariable String id) {
        boolean deleted = locationService.delete(CurrentUser.id(), id);
        return Map.of("deleted", deleted, "message", deleted
                ? "Office deleted"
                : "Office has attendance history, so it was deactivated instead of deleted");
    }

    // ---------------------------------------------------------------- leave

    @GetMapping("/leaves")
    public List<LeaveResponse> leaves(@RequestParam(required = false) LeaveStatus status) {
        return leaveService.all(status);
    }

    @PostMapping("/leaves/{id}/review")
    public LeaveResponse review(@PathVariable String id, @Valid @RequestBody LeaveReviewRequest request) {
        return leaveService.review(CurrentUser.id(), id, request);
    }

    // ---------------------------------------------------------------- holidays

    @PostMapping("/holidays")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<HolidayResponse> createHoliday(@Valid @RequestBody HolidayRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(holidayService.create(request));
    }

    @DeleteMapping("/holidays/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteHoliday(@PathVariable String id) {
        holidayService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
