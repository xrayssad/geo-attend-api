package com.geoattend.dto.response;

import java.time.LocalDate;

public record AttendanceSummaryResponse(
        LocalDate from,
        LocalDate to,
        int workingDays,
        int present,
        int late,
        int absent,
        int onLeave,
        long totalWorkedMinutes,
        String averageCheckIn,
        int punctualityRate,
        int attendanceRate,
        int currentStreak) {
}
