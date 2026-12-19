package com.geoattend.dto.request;

import com.geoattend.model.enums.AccountStatus;
import com.geoattend.model.enums.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @NotBlank @Size(min = 2, max = 100) String fullName,
        @NotBlank @Size(min = 2, max = 50) String employeeCode,
        @Size(max = 30) String phone,
        @Size(max = 100) String department,
        @Size(max = 100) String jobTitle,
        @NotNull Role role,
        @NotNull AccountStatus status,
        /* empty or null = may sign in at any active office */
        String assignedLocationId) {
}
