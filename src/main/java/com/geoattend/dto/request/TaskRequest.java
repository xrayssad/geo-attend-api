package com.geoattend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TaskRequest(
        @NotBlank(message = "Task content is required") @Size(max = 2000) String content) {
}
