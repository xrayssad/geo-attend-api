package com.geoattend.model;

import com.geoattend.model.enums.AttendanceStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** One record per employee per working day. */
@Entity
@Table(name = "attendances",
        uniqueConstraints = @UniqueConstraint(name = "uk_attendance_user_day", columnNames = {"user_id", "work_date"}),
        indexes = @Index(name = "idx_attendance_work_date", columnList = "work_date"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Attendance {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "location_id")
    private Location location;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AttendanceStatus status;

    // ---- check-in ----
    @Column(name = "check_in_time")
    private LocalDateTime checkInTime;
    @Column(name = "check_in_lat")
    private Double checkInLat;
    @Column(name = "check_in_lng")
    private Double checkInLng;
    @Column(name = "check_in_accuracy")
    private Double checkInAccuracy;
    @Column(name = "check_in_distance")
    private Double checkInDistance;

    // ---- check-out ----
    @Column(name = "check_out_time")
    private LocalDateTime checkOutTime;
    @Column(name = "check_out_lat")
    private Double checkOutLat;
    @Column(name = "check_out_lng")
    private Double checkOutLng;
    @Column(name = "check_out_accuracy")
    private Double checkOutAccuracy;
    @Column(name = "check_out_distance")
    private Double checkOutDistance;

    /** True when the system closed the day because the employee forgot to check out. */
    @Column(name = "auto_checked_out", nullable = false)
    private boolean autoCheckedOut;

    @Column(name = "late_minutes", nullable = false)
    private int lateMinutes;

    @Column(name = "worked_minutes")
    private Integer workedMinutes;

    @Column(name = "device_id", length = 100)
    private String deviceId;

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Column(name = "user_agent", length = 300)
    private String userAgent;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
