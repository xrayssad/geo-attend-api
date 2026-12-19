package com.geoattend.dto.response;

import com.geoattend.model.User;

import java.time.LocalDateTime;

public record UserResponse(
        String id,
        String fullName,
        String email,
        String employeeCode,
        String phone,
        String department,
        String jobTitle,
        String role,
        String status,
        String assignedLocationId,
        String assignedLocationName,
        boolean deviceBound,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt) {

    /** Caller must have the assigned location initialised (or be inside a transaction). */
    public static UserResponse from(User u) {
        return new UserResponse(
                u.getId(), u.getFullName(), u.getEmail(), u.getEmployeeCode(), u.getPhone(),
                u.getDepartment(), u.getJobTitle(), u.getRole().name(), u.getStatus().name(),
                u.getAssignedLocation() == null ? null : u.getAssignedLocation().getId(),
                u.getAssignedLocation() == null ? null : u.getAssignedLocation().getName(),
                u.getBoundDeviceId() != null, u.getLastLoginAt(), u.getCreatedAt());
    }
}
