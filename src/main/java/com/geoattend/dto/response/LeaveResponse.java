package com.geoattend.dto.response;

import com.geoattend.model.LeaveRequest;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

public record LeaveResponse(
        String id,
        String userId,
        String userFullName,
        String department,
        String type,
        LocalDate startDate,
        LocalDate endDate,
        long days,
        String reason,
        String status,
        String reviewedByName,
        String reviewNote,
        LocalDateTime reviewedAt,
        LocalDateTime createdAt) {

    public static LeaveResponse from(LeaveRequest l) {
        return new LeaveResponse(l.getId(), l.getUser().getId(), l.getUser().getFullName(), l.getUser().getDepartment(),
                l.getType().name(), l.getStartDate(), l.getEndDate(),
                ChronoUnit.DAYS.between(l.getStartDate(), l.getEndDate()) + 1,
                l.getReason(), l.getStatus().name(),
                l.getReviewedBy() == null ? null : l.getReviewedBy().getFullName(),
                l.getReviewNote(), l.getReviewedAt(), l.getCreatedAt());
    }
}
