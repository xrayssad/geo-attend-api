package com.geoattend.service;

import com.geoattend.config.AppProperties;
import com.geoattend.dto.request.LoginRequest;
import com.geoattend.dto.request.RegisterRequest;
import com.geoattend.dto.response.AuthResponse;
import com.geoattend.dto.response.UserResponse;
import com.geoattend.exception.ApiException;
import com.geoattend.model.User;
import com.geoattend.model.enums.AccountStatus;
import com.geoattend.model.enums.Role;
import com.geoattend.repository.UserRepository;
import com.geoattend.security.JwtTokenProvider;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final AppProperties props;
    private final Clock clock;

    /** Compared against when the email is unknown, so response time does not reveal which emails exist. */
    private String dummyHash;

    @PostConstruct
    void init() {
        dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("This email is already registered");
        }
        String code = request.employeeCode().trim();
        if (userRepository.existsByEmployeeCode(code)) {
            throw ApiException.conflict("This employee number is already registered");
        }
        boolean approval = props.getRegistration().isRequireApproval();
        User user = userRepository.save(User.builder()
                .fullName(request.fullName().trim())
                .email(email)
                .employeeCode(code)
                .phone(blankToNull(request.phone()))
                .department(blankToNull(request.department()))
                .passwordHash(passwordEncoder.encode(request.password()))
                .role(Role.EMPLOYEE)
                .status(approval ? AccountStatus.PENDING : AccountStatus.ACTIVE)
                .build());

        if (approval) {
            return new AuthResponse(null, null, UserResponse.from(user),
                    "Account created. An administrator must approve it before you can sign in.");
        }
        var token = tokenProvider.generateToken(user.getId(), user.getEmail(), user.getRole().name());
        return new AuthResponse(token.token(), token.expiresAt(), UserResponse.from(user), "Welcome!");
    }

    /**
     * Not rolled back on failure: the failed-attempt counter and lockout must be saved
     * even though the login is refused.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse login(LoginRequest request, String ipAddress) {
        LocalDateTime now = LocalDateTime.now(clock);
        User user = userRepository.findByEmailIgnoreCase(request.email().trim()).orElse(null);
        if (user == null) {
            passwordEncoder.matches(request.password(), dummyHash);
            throw invalidCredentials();
        }
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            long minutes = Math.max(1, Duration.between(now, user.getLockedUntil()).toMinutes() + 1);
            throw new ApiException(HttpStatus.LOCKED, "ACCOUNT_LOCKED",
                    "Too many failed attempts. Try again in " + minutes + " minute(s).");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            int failures = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(failures);
            if (failures >= props.getSecurity().getMaxLoginAttempts()) {
                user.setLockedUntil(now.plusMinutes(props.getSecurity().getLockoutMinutes()));
                user.setFailedLoginAttempts(0);
            }
            throw invalidCredentials();
        }
        if (user.getStatus() == AccountStatus.PENDING) {
            throw ApiException.forbidden("ACCOUNT_PENDING", "Your account is waiting for administrator approval.");
        }
        if (user.getStatus() == AccountStatus.SUSPENDED) {
            throw ApiException.forbidden("ACCOUNT_SUSPENDED", "Your account has been suspended. Contact your administrator.");
        }

        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(now);
        user.setLastLoginIp(ipAddress);

        var token = tokenProvider.generateToken(user.getId(), user.getEmail(), user.getRole().name());
        User withLocation = userRepository.findWithLocation(user.getId()).orElse(user);
        return new AuthResponse(token.token(), token.expiresAt(), UserResponse.from(withLocation), null);
    }

    private static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Incorrect email or password");
    }

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
