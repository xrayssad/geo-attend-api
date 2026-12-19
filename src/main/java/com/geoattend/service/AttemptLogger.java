package com.geoattend.service;

import com.geoattend.model.AttendanceAttempt;
import com.geoattend.model.enums.AttemptType;
import com.geoattend.model.enums.RejectReason;
import com.geoattend.repository.AttendanceAttemptRepository;
import com.geoattend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Writes the audit trail in its own transaction, so a rejected attempt is recorded
 * even though the check-in transaction itself rolls back.
 */
@Component
@RequiredArgsConstructor
public class AttemptLogger {

    private final AttendanceAttemptRepository attemptRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public record Entry(String userId, AttemptType type, boolean success, RejectReason reason, String message,
                        Double latitude, Double longitude, Double accuracy, Double distanceMeters,
                        String locationName, String deviceId, String ipAddress) {
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(Entry e) {
        attemptRepository.save(AttendanceAttempt.builder()
                .user(userRepository.getReferenceById(e.userId()))
                .type(e.type())
                .success(e.success())
                .reason(e.reason())
                .message(truncate(e.message(), 300))
                .latitude(e.latitude())
                .longitude(e.longitude())
                .accuracy(e.accuracy())
                .distanceMeters(e.distanceMeters())
                .locationName(e.locationName())
                .deviceId(truncate(e.deviceId(), 100))
                .ipAddress(e.ipAddress())
                .createdAt(LocalDateTime.now(clock))
                .build());
    }

    private static String truncate(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
