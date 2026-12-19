package com.geoattend.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record DashboardResponse(
        LocalDate date,
        int expectedToday,
        int checkedIn,
        int currentlyIn,
        int late,
        int notYetIn,
        int onLeave,
        long pendingLeaves,
        long pendingAccounts,
        long rejectedAttemptsToday,
        List<DayStat> trend,
        List<BoardEntry> board,
        List<LocationResponse> offices) {

    public record DayStat(LocalDate date, int present, int late, int absent, int onLeave) {
    }

    /** state: IN, OUT (checked out), NOT_IN, ON_LEAVE, OFF (not a working day for them) */
    public record BoardEntry(
            String userId,
            String fullName,
            String employeeCode,
            String department,
            String locationName,
            String state,
            boolean late,
            int lateMinutes,
            LocalDateTime checkInTime,
            LocalDateTime checkOutTime,
            Double checkInLat,
            Double checkInLng,
            Double distance) {
    }
}
