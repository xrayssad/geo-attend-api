package com.geoattend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/** All tunable application settings, bound from the "app.*" properties. */
@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    /** Time zone of the organisation; "today", lateness, etc. are computed in this zone. */
    private String timezone = "Africa/Dar_es_Salaam";

    private Cors cors = new Cors();
    private Admin admin = new Admin();
    private Attendance attendance = new Attendance();
    private Security security = new Security();
    private Registration registration = new Registration();
    private Demo demo = new Demo();

    @Getter
    @Setter
    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>(List.of("http://localhost:5173"));
    }

    @Getter
    @Setter
    public static class Admin {
        /** Bootstrap admin created on first start if no ADMIN exists. */
        private String email = "admin@geoattend.local";
        private String password = "ChangeMe@2026";
        private String fullName = "System Administrator";
    }

    @Getter
    @Setter
    public static class Attendance {
        /** Reject fixes whose reported accuracy (metres) is worse than this. */
        private double maxAccuracyMeters = 100;
        /** Reject fixes older than this (seconds), measured on the client's own clock. */
        private long maxFixAgeSeconds = 120;
        /** Speed (km/h) between two consecutive attempts above which travel is "impossible". */
        private double maxTravelSpeedKmh = 250;
        /** Bind each account to the first device that checks in. */
        private boolean enforceDeviceBinding = true;
        /** Cron (in app timezone) for closing the day: auto check-out + mark absentees. */
        private String closeDayCron = "0 50 23 * * *";
    }

    @Getter
    @Setter
    public static class Security {
        private int maxLoginAttempts = 5;
        private int lockoutMinutes = 15;
        /** Use X-Forwarded-For for the client IP (only enable behind a trusted reverse proxy). */
        private boolean trustProxy = false;
    }

    @Getter
    @Setter
    public static class Registration {
        /** Self-registered accounts must be approved by an admin before they can log in. */
        private boolean requireApproval = true;
    }

    @Getter
    @Setter
    public static class Demo {
        /** Public portfolio demo: seeds sample data and shared demo accounts, enables /api/demo/**. */
        private boolean enabled = false;
        /** Shared password of the demo accounts (shown on the login page). */
        private String password = "Demo@2026";
        private String emailDomain = "demo.geoattend.app";

        public boolean isDemoEmail(String email) {
            return enabled && email != null && email.toLowerCase().endsWith("@" + emailDomain);
        }
    }
}
