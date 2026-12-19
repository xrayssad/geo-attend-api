package com.geoattend.dto.response;

import com.geoattend.model.Attendance;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record AttendanceResponse(
        String id,
        String userId,
        String userFullName,
        String employeeCode,
        String department,
        LocalDate workDate,
        String status,
        String locationId,
        String locationName,
        LocalDateTime checkInTime,
        Double checkInLat,
        Double checkInLng,
        Double checkInAccuracy,
        Double checkInDistance,
        LocalDateTime checkOutTime,
        Double checkOutLat,
        Double checkOutLng,
        Double checkOutAccuracy,
        Double checkOutDistance,
        boolean autoCheckedOut,
        int lateMinutes,
        Integer workedMinutes,
        String notes) {

    public static AttendanceResponse from(Attendance a) {
        var u = a.getUser();
        var l = a.getLocation();
        return new AttendanceResponse(a.getId(), u.getId(), u.getFullName(), u.getEmployeeCode(), u.getDepartment(),
                a.getWorkDate(), a.getStatus().name(),
                l == null ? null : l.getId(), l == null ? null : l.getName(),
                a.getCheckInTime(), a.getCheckInLat(), a.getCheckInLng(), a.getCheckInAccuracy(), round(a.getCheckInDistance()),
                a.getCheckOutTime(), a.getCheckOutLat(), a.getCheckOutLng(), a.getCheckOutAccuracy(), round(a.getCheckOutDistance()),
                a.isAutoCheckedOut(), a.getLateMinutes(), a.getWorkedMinutes(), a.getNotes());
    }

    private static Double round(Double d) {
        return d == null ? null : Math.round(d * 10) / 10.0;
    }
}
