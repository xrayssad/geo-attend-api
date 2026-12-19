package com.geoattend.dto.request;

import com.geoattend.model.enums.Role;
import jakarta.validation.constraints.*;

public record CreateUserRequest(
        @NotBlank @Size(min = 2, max = 100) String fullName,
        @NotBlank @Email @Size(max = 100) String email,
        @NotBlank @Size(min = 2, max = 50) String employeeCode,
        @Size(max = 30) String phone,
        @Size(max = 100) String department,
        @Size(max = 100) String jobTitle,
        @NotNull Role role,
        String assignedLocationId,
        @NotBlank @Pattern(regexp = PasswordRules.REGEX, message = PasswordRules.MESSAGE) String password) {
}
