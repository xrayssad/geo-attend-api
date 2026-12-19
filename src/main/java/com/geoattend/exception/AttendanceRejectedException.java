package com.geoattend.exception;

import com.geoattend.model.enums.RejectReason;
import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.Map;

@Getter
public class AttendanceRejectedException extends ApiException {

    private final RejectReason reason;

    public AttendanceRejectedException(RejectReason reason, String message, Map<String, Object> details) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, reason.name(), message, details);
        this.reason = reason;
    }
}
