package com.geoattend.dto.request;

import jakarta.validation.constraints.*;

/**
 * A GPS fix from the browser. positionTimestamp and clientTimestamp are both epoch millis taken
 * from the device clock, so their difference is the age of the fix regardless of clock skew.
 */
public record CheckInRequest(
        @NotNull(message = "Latitude is required") @DecimalMin("-90") @DecimalMax("90") Double latitude,
        @NotNull(message = "Longitude is required") @DecimalMin("-180") @DecimalMax("180") Double longitude,
        @NotNull(message = "Accuracy is required") @PositiveOrZero Double accuracy,
        Long positionTimestamp,
        Long clientTimestamp,
        @Size(max = 100) String deviceId,
        @Size(max = 1000) String notes,
        /** Public demo only: a pretend fix for browsers that cannot locate. Refused outside demo mode. */
        Boolean simulated) {
}
