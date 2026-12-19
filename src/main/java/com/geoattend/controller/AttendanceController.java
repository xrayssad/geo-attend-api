package com.geoattend.controller;

import com.geoattend.config.AppProperties;
import com.geoattend.dto.request.CheckInRequest;
import com.geoattend.dto.response.AttendanceResponse;
import com.geoattend.dto.response.AttendanceSummaryResponse;
import com.geoattend.dto.response.TodayStatusResponse;
import com.geoattend.security.CurrentUser;
import com.geoattend.service.AttendanceService;
import com.geoattend.util.IpUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;
    private final AppProperties props;
    private final Clock clock;

    @GetMapping("/today")
    public TodayStatusResponse today() {
        return attendanceService.today(CurrentUser.id());
    }

    @PostMapping("/check-in")
    public AttendanceResponse checkIn(@Valid @RequestBody CheckInRequest request, HttpServletRequest http) {
        return attendanceService.checkIn(CurrentUser.id(), request, ip(http), http.getHeader("User-Agent"));
    }

    @PostMapping("/check-out")
    public AttendanceResponse checkOut(@Valid @RequestBody CheckInRequest request, HttpServletRequest http) {
        return attendanceService.checkOut(CurrentUser.id(), request, ip(http));
    }

    /** Defaults to the current month. */
    @GetMapping("/history")
    public List<AttendanceResponse> history(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        YearMonth month = YearMonth.now(clock);
        return attendanceService.history(CurrentUser.id(),
                from != null ? from : month.atDay(1), to != null ? to : month.atEndOfMonth());
    }

    /** month = "2026-12"; defaults to the current month. */
    @GetMapping("/summary")
    public AttendanceSummaryResponse summary(@RequestParam(required = false) String month) {
        YearMonth ym = month == null || month.isBlank() ? YearMonth.now(clock) : YearMonth.parse(month);
        return attendanceService.summary(CurrentUser.id(), ym.atDay(1), ym.atEndOfMonth());
    }

    private String ip(HttpServletRequest http) {
        return IpUtils.clientIp(http, props.getSecurity().isTrustProxy());
    }
}
