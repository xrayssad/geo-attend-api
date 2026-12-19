package com.geoattend.dto.response;

import com.geoattend.model.AttendanceAttempt;

import java.time.LocalDateTime;

public record AttemptResponse(
        String id,
        String userId,
        String userFullName,
        String type,
        boolean success,
        String reason,
        String message,
        Double latitude,
        Double longitude,
        Double accuracy,
        Double distanceMeters,
        String locationName,
        String deviceId,
        String ipAddress,
        LocalDateTime createdAt) {

    public static AttemptResponse from(AttendanceAttempt a) {
        return new AttemptResponse(a.getId(), a.getUser().getId(), a.getUser().getFullName(), a.getType().name(),
                a.isSuccess(), a.getReason() == null ? null : a.getReason().name(), a.getMessage(),
                a.getLatitude(), a.getLongitude(), a.getAccuracy(),
                a.getDistanceMeters() == null ? null : (double) Math.round(a.getDistanceMeters()),
                a.getLocationName(), a.getDeviceId(), a.getIpAddress(), a.getCreatedAt());
    }
}
