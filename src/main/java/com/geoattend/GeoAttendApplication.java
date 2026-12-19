package com.geoattend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class GeoAttendApplication {
    public static void main(String[] args) {
        // Hibernate's @CreationTimestamp/@UpdateTimestamp and the UTC conversion done by
        // hibernate.jdbc.time_zone both use the JVM zone. Hosts often run in UTC, so pin the JVM to the
        // organisation's zone (same default as app.timezone): every environment then stores and shows
        // times the same way.
        String zone = System.getenv().getOrDefault("APP_TIMEZONE", "Africa/Dar_es_Salaam");
        TimeZone.setDefault(TimeZone.getTimeZone(zone));
        SpringApplication.run(GeoAttendApplication.class, args);
    }
}
