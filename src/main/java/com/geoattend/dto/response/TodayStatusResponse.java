package com.geoattend.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Everything the check-in screen needs in a single call. */
public record TodayStatusResponse(
        LocalDate date,
        LocalDateTime serverTime,
        boolean workDay,
        String holidayName,
        LeaveResponse leave,
        AttendanceResponse attendance,
        List<LocationResponse> offices,
        double maxAccuracyMeters,
        boolean deviceBound) {
}
