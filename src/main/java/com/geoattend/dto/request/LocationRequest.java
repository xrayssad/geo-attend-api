package com.geoattend.dto.request;

import jakarta.validation.constraints.*;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;

public record LocationRequest(
        @NotBlank(message = "Name is required") @Size(max = 100) String name,
        @Size(max = 255) String address,
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude,
        @NotNull(message = "Radius is required")
        @DecimalMin(value = "10", message = "Radius must be at least 10 m")
        @DecimalMax(value = "5000", message = "Radius must be at most 5000 m") Double radius,
        Boolean active,
        @NotNull(message = "Work start time is required") LocalTime workStart,
        @NotNull(message = "Work end time is required") LocalTime workEnd,
        @Min(0) @Max(240) Integer graceMinutes,
        @NotEmpty(message = "Choose at least one working day") Set<DayOfWeek> workDays,
        @Size(max = 500) String allowedIps,
        Boolean requireCheckoutInside) {
}
