package com.geoattend.dto.response;

import com.geoattend.model.Location;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;

public record LocationResponse(
        String id,
        String name,
        String address,
        double latitude,
        double longitude,
        double radius,
        boolean active,
        LocalTime workStart,
        LocalTime workEnd,
        int graceMinutes,
        Set<DayOfWeek> workDays,
        String allowedIps,
        boolean requireCheckoutInside) {

    public static LocationResponse from(Location l) {
        return new LocationResponse(l.getId(), l.getName(), l.getAddress(), l.getLatitude(), l.getLongitude(),
                l.getRadius(), l.isActive(), l.getWorkStart(), l.getWorkEnd(), l.getGraceMinutes(),
                l.workDaySet(), l.getAllowedIps(), l.isRequireCheckoutInside());
    }
}
