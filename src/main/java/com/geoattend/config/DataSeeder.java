package com.geoattend.config;

import com.geoattend.model.User;
import com.geoattend.model.enums.AccountStatus;
import com.geoattend.model.enums.Role;
import com.geoattend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/** Creates the first administrator account when the database has none. */
@Slf4j
@Component
@Order(1) // before DemoSeeder: the demo admin must not count as "an admin already exists"
@RequiredArgsConstructor
public class DataSeeder implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties props;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // shared demo admins (demo mode) do not count: the owner still needs a private account
        boolean realAdminExists = userRepository.findAll().stream()
                .anyMatch(u -> u.getRole() == Role.ADMIN && !props.getDemo().isDemoEmail(u.getEmail()));
        if (realAdminExists) {
            return;
        }
        AppProperties.Admin a = props.getAdmin();
        String email = a.getEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            log.warn("No ADMIN exists, but {} is already taken by a non-admin account; not seeding.", email);
            return;
        }
        userRepository.save(User.builder()
                .fullName(a.getFullName())
                .email(email)
                .employeeCode("ADMIN-001")
                .passwordHash(passwordEncoder.encode(a.getPassword()))
                .role(Role.ADMIN)
                .status(AccountStatus.ACTIVE)
                .build());
        log.warn("Created initial administrator {} - sign in and change the password immediately.", email);
    }
}
