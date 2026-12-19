package com.geoattend.dto.request;

import jakarta.validation.constraints.*;

public record RegisterRequest(
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 100, message = "Full name must be 2-100 characters") String fullName,
        @NotBlank(message = "Email is required") @Email(message = "Invalid email format")
        @Size(max = 100) String email,
        @NotBlank(message = "Employee number is required")
        @Size(min = 2, max = 50, message = "Employee number must be 2-50 characters") String employeeCode,
        @Size(max = 30) String phone,
        @Size(max = 100) String department,
        @NotBlank(message = "Password is required")
        @Pattern(regexp = PasswordRules.REGEX, message = PasswordRules.MESSAGE) String password) {
}
