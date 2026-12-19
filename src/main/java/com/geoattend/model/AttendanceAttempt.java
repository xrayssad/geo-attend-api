package com.geoattend.model;

import com.geoattend.model.enums.AttemptType;
import com.geoattend.model.enums.RejectReason;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** Audit trail of every check-in / check-out attempt, successful or not. */
@Entity
@Table(name = "attendance_attempts",
        indexes = {
                @Index(name = "idx_attempt_created", columnList = "created_at"),
                @Index(name = "idx_attempt_user", columnList = "user_id")
        })
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AttendanceAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AttemptType type;

    @Column(nullable = false)
    private boolean success;

    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private RejectReason reason;

    @Column(length = 300)
    private String message;

    private Double latitude;
    private Double longitude;
    private Double accuracy;

    /** Distance in metres to the nearest allowed office. */
    @Column(name = "distance_m")
    private Double distanceMeters;

    @Column(name = "location_name", length = 100)
    private String locationName;

    @Column(name = "device_id", length = 100)
    private String deviceId;

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
