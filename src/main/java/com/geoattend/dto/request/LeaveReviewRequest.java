package com.geoattend.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LeaveReviewRequest(@NotNull Boolean approve, @Size(max = 500) String note) {
}
