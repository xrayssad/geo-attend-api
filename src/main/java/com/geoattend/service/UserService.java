package com.geoattend.service;

import com.geoattend.dto.request.*;
import com.geoattend.dto.response.UserResponse;
import com.geoattend.exception.ApiException;
import com.geoattend.model.Location;
import com.geoattend.model.User;
import com.geoattend.model.enums.AccountStatus;
import com.geoattend.model.enums.Role;
import com.geoattend.repository.LocationRepository;
import com.geoattend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

import static com.geoattend.service.AuthService.blankToNull;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final LocationRepository locationRepository;
    private final PasswordEncoder passwordEncoder;
    private final com.geoattend.config.AppProperties props;

    // ---------------------------------------------------------------- self-service

    @Transactional(readOnly = true)
    public UserResponse me(String userId) {
        return UserResponse.from(load(userId));
    }

    @Transactional
    public UserResponse updateProfile(String userId, ProfileUpdateRequest req) {
        User u = load(userId);
        u.setFullName(req.fullName().trim());
        u.setPhone(blankToNull(req.phone()));
        return UserResponse.from(u);
    }

    @Transactional
    public void changePassword(String userId, ChangePasswordRequest req) {
        User u = load(userId);
        guardDemo(u);
        if (!passwordEncoder.matches(req.currentPassword(), u.getPasswordHash())) {
            throw ApiException.badRequest("Current password is incorrect");
        }
        if (req.currentPassword().equals(req.newPassword())) {
            throw ApiException.badRequest("The new password must be different from the current one");
        }
        u.setPasswordHash(passwordEncoder.encode(req.newPassword()));
    }

    // ---------------------------------------------------------------- administration

    @Transactional(readOnly = true)
    public List<UserResponse> search(String q, AccountStatus status) {
        return userRepository.search(q == null ? "" : q.trim(), status).stream().map(UserResponse::from).toList();
    }

    @Transactional
    public UserResponse create(CreateUserRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("This email is already registered");
        }
        if (userRepository.existsByEmployeeCode(req.employeeCode().trim())) {
            throw ApiException.conflict("This employee number is already registered");
        }
        User u = userRepository.save(User.builder()
                .fullName(req.fullName().trim())
                .email(email)
                .employeeCode(req.employeeCode().trim())
                .phone(blankToNull(req.phone()))
                .department(blankToNull(req.department()))
                .jobTitle(blankToNull(req.jobTitle()))
                .role(req.role())
                .status(AccountStatus.ACTIVE)
                .assignedLocation(resolveLocation(req.assignedLocationId()))
                .passwordHash(passwordEncoder.encode(req.password()))
                .build());
        return UserResponse.from(u);
    }

    @Transactional
    public UserResponse update(String actorId, String userId, UpdateUserRequest req) {
        User u = load(userId);
        guardDemo(u);
        String code = req.employeeCode().trim();
        if (!code.equals(u.getEmployeeCode()) && userRepository.existsByEmployeeCode(code)) {
            throw ApiException.conflict("This employee number is already used by someone else");
        }
        if (actorId.equals(userId) && (req.role() != Role.ADMIN || req.status() != AccountStatus.ACTIVE)) {
            throw ApiException.badRequest("You cannot remove your own admin rights or deactivate yourself");
        }
        u.setFullName(req.fullName().trim());
        u.setEmployeeCode(code);
        u.setPhone(blankToNull(req.phone()));
        u.setDepartment(blankToNull(req.department()));
        u.setJobTitle(blankToNull(req.jobTitle()));
        u.setRole(req.role());
        u.setStatus(req.status());
        u.setAssignedLocation(resolveLocation(req.assignedLocationId()));
        return UserResponse.from(u);
    }

    @Transactional
    public UserResponse approve(String userId) {
        User u = load(userId);
        if (u.getStatus() != AccountStatus.PENDING) {
            throw ApiException.badRequest("Only pending accounts can be approved");
        }
        u.setStatus(AccountStatus.ACTIVE);
        return UserResponse.from(u);
    }

    @Transactional
    public UserResponse resetDevice(String userId) {
        User u = load(userId);
        u.setBoundDeviceId(null);
        return UserResponse.from(u);
    }

    @Transactional
    public void resetPassword(String userId, ResetPasswordRequest req) {
        User u = load(userId);
        guardDemo(u);
        u.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        u.setFailedLoginAttempts(0);
        u.setLockedUntil(null);
    }

    /** In demo mode the shared demo accounts cannot be locked, renamed or have their password changed. */
    private void guardDemo(User u) {
        if (props.getDemo().isDemoEmail(u.getEmail())) {
            throw ApiException.badRequest("Demo accounts are shared with other visitors and cannot be changed. Create your own user to try this.");
        }
    }

    private Location resolveLocation(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        return locationRepository.findById(id).orElseThrow(() -> ApiException.notFound("Office"));
    }

    private User load(String userId) {
        return userRepository.findWithLocation(userId).orElseThrow(() -> ApiException.notFound("User"));
    }
}
