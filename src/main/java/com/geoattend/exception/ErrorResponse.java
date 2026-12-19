package com.geoattend.exception;

import java.time.Instant;
import java.util.Map;

public record ErrorResponse(int status, String code, String message, Map<String, Object> details, Instant timestamp) {

    public static ErrorResponse of(int status, String code, String message, Map<String, Object> details) {
        return new ErrorResponse(status, code, message, details == null ? Map.of() : details, Instant.now());
    }
}
