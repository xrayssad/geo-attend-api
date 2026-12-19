package com.geoattend.demo;

import com.geoattend.config.AppProperties;
import com.geoattend.dto.response.LocationResponse;
import com.geoattend.exception.ApiException;
import com.geoattend.model.User;
import com.geoattend.repository.AttendanceRepository;
import com.geoattend.repository.LocationRepository;
import com.geoattend.repository.UserRepository;
import com.geoattend.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Helpers for the public portfolio demo; every endpoint except /info answers 404 when demo mode is off. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DemoController {

    private final AppProperties props;
    private final LocationRepository locationRepository;
    private final UserRepository userRepository;
    private final AttendanceRepository attendanceRepository;
    private final Clock clock;

    public record DemoAccount(String role, String name, String email) {
    }

    public record DemoInfo(boolean enabled, String password, List<DemoAccount> accounts) {
    }

    public record Position(@NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
                           @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude,
                           Double accuracy) {
    }

    /** Cheap, DB-free liveness check (also used to wake the free server). */
    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }

    @GetMapping("/demo/info")
    public DemoInfo info() {
        if (!props.getDemo().isEnabled()) {
            return new DemoInfo(false, null, List.of());
        }
        return new DemoInfo(true, props.getDemo().getPassword(), DemoAccounts.ALL.stream()
                .filter(DemoAccounts.Account::listed)
                .map(a -> new DemoAccount(a.role().name(), a.fullName(), DemoSeeder.email(a.key(), props)))
                .toList());
    }

    /** Moves the demo office to the visitor so the geofence check can pass wherever they are. */
    @PostMapping("/demo/office-here")
    @Transactional
    public LocationResponse officeHere(@Valid @RequestBody Position p) {
        requireDemo();
        var office = locationRepository.findAllByOrderByName().stream()
                .filter(l -> DemoAccounts.OFFICE_NAME.equals(l.getName()))
                .findFirst().orElseThrow(() -> ApiException.notFound("Demo office"));
        office.setLatitude(p.latitude());
        office.setLongitude(p.longitude());
        // laptops locate by Wi-Fi (hundreds of metres); size the fence so the next fix still lands inside
        double acc = p.accuracy() == null ? 0 : p.accuracy();
        office.setRadius(Math.max(150, Math.min(3000, Math.ceil(acc * 2 / 50) * 50)));
        office.setActive(true);
        office.setAllowedIps(null);
        userRepository.findById(CurrentUser.id())
                .ifPresent(u -> office.setUpdatedBy(u.getFullName() + " (demo: moved to visitor)"));
        office.setUpdatedAt(java.time.LocalDateTime.now(clock));
        return LocationResponse.from(office);
    }

    /** Deletes the caller's attendance for today so check-in can be tried again. */
    @PostMapping("/demo/reset-today")
    @Transactional
    public ResponseEntity<Void> resetToday() {
        requireDemo();
        User u = userRepository.findById(CurrentUser.id()).orElseThrow(() -> ApiException.notFound("User"));
        attendanceRepository.findByUserAndWorkDate(u, LocalDate.now(clock)).ifPresent(attendanceRepository::delete);
        return ResponseEntity.noContent().build();
    }

    private void requireDemo() {
        if (!props.getDemo().isEnabled()) {
            throw ApiException.notFound("Page");
        }
    }
}
