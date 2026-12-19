package com.geoattend.service;

import com.geoattend.dto.request.LocationRequest;
import com.geoattend.dto.response.LocationResponse;
import com.geoattend.exception.ApiException;
import com.geoattend.model.Location;
import com.geoattend.model.User;
import com.geoattend.repository.LocationRepository;
import com.geoattend.repository.UserRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LocationService {

    private final LocationRepository locationRepository;
    private final EntityManager em;
    private final UserRepository userRepository;
    private final java.time.Clock clock;

    @Transactional(readOnly = true)
    public List<LocationResponse> all() {
        return locationRepository.findAllByOrderByName().stream().map(LocationResponse::from).toList();
    }

    @Transactional
    public LocationResponse create(String actorId, LocationRequest req) {
        Location l = new Location();
        apply(l, req);
        stamp(l, actorId);
        return LocationResponse.from(locationRepository.save(l));
    }

    @Transactional
    public LocationResponse update(String actorId, String id, LocationRequest req) {
        Location l = locationRepository.findById(id).orElseThrow(() -> ApiException.notFound("Office"));
        apply(l, req);
        stamp(l, actorId);
        return LocationResponse.from(l);
    }

    /**
     * Deletes an office that has never been used. An office with attendance history is
     * deactivated instead, so the history stays intact. Returns true if it was deleted.
     */
    @Transactional
    public boolean delete(String actorId, String id) {
        Location l = locationRepository.findById(id).orElseThrow(() -> ApiException.notFound("Office"));
        Long used = em.createQuery("SELECT COUNT(a) FROM Attendance a WHERE a.location = :l", Long.class)
                .setParameter("l", l).getSingleResult();
        if (used > 0) {
            l.setActive(false);
            stamp(l, actorId);
            return false;
        }
        em.createQuery("UPDATE User u SET u.assignedLocation = null WHERE u.assignedLocation = :l")
                .setParameter("l", l).executeUpdate();
        locationRepository.delete(l);
        return true;
    }

    /** Records who changed the office ("Grace Mushi (Manager)") and when, in office time. */
    private void stamp(Location l, String userId) {
        l.setUpdatedBy(actor(userId));
        l.setUpdatedAt(java.time.LocalDateTime.now(clock));
    }

    private String actor(String userId) {
        return userRepository.findById(userId)
                .map(u -> u.getFullName() + " (" + u.getRole().name().charAt(0) + u.getRole().name().substring(1).toLowerCase() + ")")
                .orElse("unknown");
    }

    private static void apply(Location l, LocationRequest r) {
        if (!r.workEnd().isAfter(r.workStart())) {
            throw ApiException.badRequest("Work end time must be after work start time");
        }
        l.setName(r.name().trim());
        l.setAddress(AuthService.blankToNull(r.address()));
        l.setLatitude(r.latitude());
        l.setLongitude(r.longitude());
        l.setRadius(r.radius());
        l.setActive(r.active() == null || r.active());
        l.setWorkStart(r.workStart());
        l.setWorkEnd(r.workEnd());
        l.setGraceMinutes(r.graceMinutes() == null ? 0 : r.graceMinutes());
        l.setWorkDays(r.workDays().stream().sorted().map(DayOfWeek::name).collect(Collectors.joining(",")));
        l.setAllowedIps(AuthService.blankToNull(r.allowedIps()));
        l.setRequireCheckoutInside(Boolean.TRUE.equals(r.requireCheckoutInside()));
    }
}
