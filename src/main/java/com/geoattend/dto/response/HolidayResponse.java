package com.geoattend.dto.response;

import com.geoattend.model.Holiday;

import java.time.LocalDate;

public record HolidayResponse(String id, LocalDate date, String name) {
    public static HolidayResponse from(Holiday h) {
        return new HolidayResponse(h.getId(), h.getDate(), h.getName());
    }
}
