package com.geoattend.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * An office / work site with a circular geofence and its working schedule.
 */
@Entity
@Table(name = "locations")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Location {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 255)
    private String address;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    /** Geofence radius in metres. */
    @Column(nullable = false)
    private Double radius;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "work_start", nullable = false)
    private LocalTime workStart;

    @Column(name = "work_end", nullable = false)
    private LocalTime workEnd;

    /** Minutes after workStart before a check-in counts as LATE. */
    @Column(name = "grace_minutes", nullable = false)
    private int graceMinutes;

    /** Comma separated DayOfWeek names, e.g. "MONDAY,TUESDAY". */
    @Column(name = "work_days", nullable = false, length = 80)
    private String workDays;

    /**
     * Optional comma separated list of allowed client IPs / prefixes / CIDR blocks
     * (e.g. the office Wi-Fi public IP). Empty = no IP restriction.
     */
    @Column(name = "allowed_ips", length = 500)
    private String allowedIps;

    /** If true, check-out must also happen inside the geofence. */
    @Column(name = "require_checkout_inside", nullable = false)
    private boolean requireCheckoutInside;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    /** Who last created / changed this office (name and role), for audit. */
    @Column(name = "updated_by", length = 150)
    private String updatedBy;

    /** Set from the app clock (office time zone) by whoever changes the office, not the JVM zone. */
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public Set<DayOfWeek> workDaySet() {
        if (workDays == null || workDays.isBlank()) {
            return EnumSet.noneOf(DayOfWeek.class);
        }
        return Arrays.stream(workDays.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(DayOfWeek::valueOf)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(DayOfWeek.class)));
    }

    public boolean isWorkDay(DayOfWeek day) {
        return workDaySet().contains(day);
    }
}
