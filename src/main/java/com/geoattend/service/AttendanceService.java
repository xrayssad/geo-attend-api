package com.geoattend.service;

import com.geoattend.config.AppProperties;
import com.geoattend.dto.request.CheckInRequest;
import com.geoattend.dto.response.*;
import com.geoattend.exception.ApiException;
import com.geoattend.exception.AttendanceRejectedException;
import com.geoattend.model.Attendance;
import com.geoattend.model.LeaveRequest;
import com.geoattend.model.Location;
import com.geoattend.model.User;
import com.geoattend.model.enums.AttemptType;
import com.geoattend.model.enums.AttendanceStatus;
import com.geoattend.model.enums.LeaveStatus;
import com.geoattend.model.enums.RejectReason;
import com.geoattend.repository.AttendanceAttemptRepository;
import com.geoattend.repository.AttendanceRepository;
import com.geoattend.repository.LeaveRequestRepository;
import com.geoattend.repository.LocationRepository;
import com.geoattend.repository.UserRepository;
import com.geoattend.util.GeoUtils;
import com.geoattend.util.IpUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Geofenced check-in / check-out. Every rule is enforced here, on the server: the browser
 * only supplies a GPS fix, which is never trusted beyond the checks below.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceService {

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final AttendanceRepository attendanceRepository;
    private final AttendanceAttemptRepository attemptRepository;
    private final LocationRepository locationRepository;
    private final LeaveRequestRepository leaveRepository;
    private final UserRepository userRepository;
    private final AttemptLogger attemptLogger;
    private final WorkCalendar calendar;
    private final AppProperties props;
    private final Clock clock;

    /** Per-request context used for validation and audit logging. */
    private record Ctx(User user, AttemptType type, CheckInRequest req, String ip) {
    }

    private record OfficeMatch(Location location, double distance) {
    }

    // ------------------------------------------------------------------ check-in

    @Transactional(noRollbackFor = AttendanceRejectedException.class)
    public AttendanceResponse checkIn(String userId, CheckInRequest req, String ip, String userAgent) {
        User user = loadActiveUser(userId);
        Ctx ctx = new Ctx(user, AttemptType.CHECK_IN, req, ip);
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();

        Optional<Attendance> existing = attendanceRepository.findByUserAndWorkDate(user, today);
        if (existing.isPresent() && existing.get().getCheckInTime() != null) {
            throw reject(ctx, RejectReason.ALREADY_CHECKED_IN,
                    "You already checked in today at " + existing.get().getCheckInTime().format(HM) + ".", null, null);
        }

        boolean simulated = acceptSimulated(ctx);
        validateFix(ctx, now);
        if (!simulated) validateTravel(ctx, now);
        validateDevice(ctx);
        OfficeMatch match = matchOffice(ctx);
        validateIp(ctx, match);

        Location loc = match.location();
        AttendanceStatus status = AttendanceStatus.PRESENT;
        int lateMinutes = 0;
        boolean scheduled = loc.isWorkDay(today.getDayOfWeek()) && calendar.holidayName(today) == null;
        if (scheduled) {
            LocalDateTime start = today.atTime(loc.getWorkStart());
            if (now.isAfter(start.plusMinutes(loc.getGraceMinutes()))) {
                status = AttendanceStatus.LATE;
                lateMinutes = (int) Duration.between(start, now).toMinutes();
            }
        }

        Attendance a = existing.orElseGet(() -> Attendance.builder().user(user).workDate(today).build());
        a.setLocation(loc);
        a.setStatus(status);
        a.setLateMinutes(lateMinutes);
        a.setCheckInTime(now);
        a.setCheckInLat(req.latitude());
        a.setCheckInLng(req.longitude());
        a.setCheckInAccuracy(req.accuracy());
        a.setCheckInDistance(match.distance());
        a.setDeviceId(req.deviceId());
        a.setIpAddress(ip);
        a.setUserAgent(userAgent == null ? null : userAgent.substring(0, Math.min(300, userAgent.length())));
        a.setNotes(blankToNull(simulated ? (SIMULATED_NOTE + " " + nullToEmpty(req.notes())).trim() : req.notes()));

        if (props.getAttendance().isEnforceDeviceBinding() && user.getBoundDeviceId() == null && req.deviceId() != null) {
            user.setBoundDeviceId(req.deviceId());
        }

        try {
            a = attendanceRepository.saveAndFlush(a);
        } catch (DataIntegrityViolationException e) {
            // two simultaneous check-ins from the same user
            throw new ApiException(HttpStatus.CONFLICT, RejectReason.ALREADY_CHECKED_IN.name(),
                    "You already checked in today.");
        }

        logSuccess(ctx, match, (status == AttendanceStatus.LATE
                ? "Checked in " + lateMinutes + " min late" : "Checked in on time") + (simulated ? " (simulated GPS, demo)" : ""));
        return AttendanceResponse.from(a);
    }

    // ------------------------------------------------------------------ check-out

    @Transactional(noRollbackFor = AttendanceRejectedException.class)
    public AttendanceResponse checkOut(String userId, CheckInRequest req, String ip) {
        User user = loadActiveUser(userId);
        Ctx ctx = new Ctx(user, AttemptType.CHECK_OUT, req, ip);
        LocalDateTime now = LocalDateTime.now(clock);

        Attendance a = attendanceRepository.findByUserAndWorkDate(user, now.toLocalDate())
                .filter(x -> x.getCheckInTime() != null)
                .orElseThrow(() -> reject(ctx, RejectReason.NOT_CHECKED_IN,
                        "You have not checked in today.", null, null));
        if (a.getCheckOutTime() != null) {
            throw reject(ctx, RejectReason.ALREADY_CHECKED_OUT,
                    "You already checked out today at " + a.getCheckOutTime().format(HM) + ".", null, null);
        }

        boolean simulated = acceptSimulated(ctx);
        validateFix(ctx, now);
        if (!simulated) validateTravel(ctx, now);
        validateDevice(ctx);

        Location loc = a.getLocation();
        Double distance = null;
        if (loc != null) {
            distance = GeoUtils.distanceMeters(req.latitude(), req.longitude(), loc.getLatitude(), loc.getLongitude());
            if (loc.isRequireCheckoutInside() && distance > loc.getRadius()) {
                throw reject(ctx, RejectReason.OUTSIDE_GEOFENCE,
                        String.format("You are %d m from %s. Check-out must be done inside the office area (%d m).",
                                Math.round(distance), loc.getName(), Math.round(loc.getRadius())),
                        new OfficeMatch(loc, distance), null);
            }
            if (loc.getAllowedIps() != null && !loc.getAllowedIps().isBlank() && loc.isRequireCheckoutInside()) {
                validateIp(ctx, new OfficeMatch(loc, distance));
            }
        }

        a.setCheckOutTime(now);
        a.setCheckOutLat(req.latitude());
        a.setCheckOutLng(req.longitude());
        a.setCheckOutAccuracy(req.accuracy());
        a.setCheckOutDistance(distance);
        a.setWorkedMinutes((int) Duration.between(a.getCheckInTime(), now).toMinutes());
        String outNote = simulated ? (SIMULATED_OUT_NOTE + " " + nullToEmpty(req.notes())).trim() : req.notes();
        if (outNote != null && !outNote.isBlank()) {
            a.setNotes(a.getNotes() == null ? outNote : a.getNotes() + "\n" + outNote);
        }

        logSuccess(ctx, loc == null ? null : new OfficeMatch(loc, distance == null ? 0 : distance),
                simulated ? "Checked out (simulated GPS, demo)" : "Checked out");
        return AttendanceResponse.from(a);
    }

    // ------------------------------------------------------------------ queries

    @Transactional(readOnly = true)
    public TodayStatusResponse today(String userId) {
        User user = userRepository.findWithLocation(userId).orElseThrow(() -> ApiException.notFound("User"));
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        String holiday = calendar.holidayName(today);
        LeaveResponse leave = leaveRepository
                .findOverlapping(user, today, today, List.of(LeaveStatus.APPROVED)).stream()
                .findFirst().map(LeaveResponse::from).orElse(null);
        AttendanceResponse attendance = attendanceRepository.findByUserAndWorkDate(user, today)
                .map(AttendanceResponse::from).orElse(null);
        List<LocationResponse> offices = candidateOffices(user).stream().map(LocationResponse::from).toList();
        return new TodayStatusResponse(today, now, calendar.isScheduledDay(user, today) && holiday == null,
                holiday, leave, attendance, offices, props.getAttendance().getMaxAccuracyMeters(),
                user.getBoundDeviceId() != null);
    }

    @Transactional(readOnly = true)
    public List<AttendanceResponse> history(String userId, LocalDate from, LocalDate to) {
        User user = userRepository.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        checkRange(from, to);
        return attendanceRepository.findByUserAndWorkDateBetweenOrderByWorkDateDesc(user, from, to).stream()
                .map(AttendanceResponse::from).toList();
    }

    /** Monthly (or any range) statistics for one employee. Days in the future are ignored. */
    @Transactional(readOnly = true)
    public AttendanceSummaryResponse summary(String userId, LocalDate from, LocalDate to) {
        User user = userRepository.findWithLocation(userId).orElseThrow(() -> ApiException.notFound("User"));
        checkRange(from, to);
        LocalDate today = LocalDate.now(clock);
        LocalDate end = to.isAfter(today) ? today : to;

        Map<LocalDate, Attendance> records = attendanceRepository
                .findByUserAndWorkDateBetweenOrderByWorkDateDesc(user, from, to).stream()
                .collect(Collectors.toMap(Attendance::getWorkDate, Function.identity(), (x, y) -> x));
        Map<LocalDate, String> holidays = calendar.holidays(from, to);
        List<LeaveRequest> leaves = leaveRepository.findOverlapping(user, from, to, List.of(LeaveStatus.APPROVED));

        int working = 0, present = 0, late = 0, absent = 0, onLeave = 0;
        long worked = 0, checkInMinutesSum = 0;
        int checkIns = 0;

        LocalDate joined = user.getCreatedAt() == null ? from : user.getCreatedAt().toLocalDate();
        for (LocalDate d = from.isBefore(joined) ? joined : from; !d.isAfter(end); d = d.plusDays(1)) {
            boolean scheduled = calendar.isScheduledDay(user, d) && !holidays.containsKey(d);
            Attendance a = records.get(d);
            if (scheduled) {
                working++;
            }
            if (a != null && a.getCheckInTime() != null) {
                present++;
                if (a.getStatus() == AttendanceStatus.LATE) {
                    late++;
                }
                checkIns++;
                checkInMinutesSum += a.getCheckInTime().getHour() * 60L + a.getCheckInTime().getMinute();
                if (a.getWorkedMinutes() != null) {
                    worked += a.getWorkedMinutes();
                }
            } else if (isOnLeave(leaves, d) || (a != null && a.getStatus() == AttendanceStatus.ON_LEAVE)) {
                if (scheduled) {
                    onLeave++;
                }
            } else if (scheduled && d.isBefore(today)) {
                absent++;
            }
        }

        String avg = checkIns == 0 ? null
                : LocalTime.MIN.plusMinutes(checkInMinutesSum / checkIns).format(HM);
        int expected = Math.max(0, working - onLeave);
        int attendanceRate = expected == 0 ? 0 : (int) Math.round(100.0 * Math.min(present, expected) / expected);
        int punctuality = present == 0 ? 0 : (int) Math.round(100.0 * (present - late) / present);

        return new AttendanceSummaryResponse(from, to, working, present, late, absent, onLeave, worked, avg,
                punctuality, attendanceRate, streak(user, today));
    }

    /** Consecutive scheduled working days (most recent first) on which the employee checked in. */
    private int streak(User user, LocalDate today) {
        LocalDate from = today.minusDays(90);
        Set<LocalDate> presentDays = attendanceRepository
                .findByUserAndWorkDateBetweenOrderByWorkDateDesc(user, from, today).stream()
                .filter(a -> a.getCheckInTime() != null)
                .map(Attendance::getWorkDate)
                .collect(Collectors.toSet());
        Map<LocalDate, String> holidays = calendar.holidays(from, today);
        int streak = 0;
        for (LocalDate d = today; !d.isBefore(from); d = d.minusDays(1)) {
            boolean scheduled = calendar.isScheduledDay(user, d) && !holidays.containsKey(d);
            if (presentDays.contains(d)) {
                streak++;
            } else if (scheduled && !d.equals(today)) {
                break; // a missed working day ends the streak (today may still be ahead)
            }
        }
        return streak;
    }

    // ------------------------------------------------------------------ validation

    private void validateFix(Ctx ctx, LocalDateTime now) {
        CheckInRequest r = ctx.req();
        double maxAcc = props.getAttendance().getMaxAccuracyMeters();
        if (r.accuracy() > maxAcc) {
            throw reject(ctx, RejectReason.LOW_ACCURACY, String.format(
                    "GPS accuracy is too low (±%d m, need ±%d m or better). Turn on high-accuracy location or move near a window and try again.",
                    Math.round(r.accuracy()), Math.round(maxAcc)), null, null);
        }
        if (r.positionTimestamp() != null && r.clientTimestamp() != null) {
            long ageSeconds = (r.clientTimestamp() - r.positionTimestamp()) / 1000;
            if (ageSeconds > props.getAttendance().getMaxFixAgeSeconds() || ageSeconds < -30) {
                throw reject(ctx, RejectReason.STALE_POSITION,
                        "Your location reading is out of date. Refresh your location and try again.", null, null);
            }
        }
    }

    static final String SIMULATED_NOTE = "[Simulated GPS: demo]";
    static final String SIMULATED_OUT_NOTE = "[Simulated GPS check-out: demo]";

    /**
     * A simulated fix is a teleport by design, so the travel check is skipped for it. It is only
     * accepted in the public demo, and the record and security log are marked as simulated.
     */
    private boolean acceptSimulated(Ctx ctx) {
        if (!Boolean.TRUE.equals(ctx.req().simulated())) {
            return false;
        }
        if (!props.getDemo().isEnabled()) {
            throw ApiException.badRequest("Simulated locations are only accepted in the public demo.");
        }
        return true;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    /** Flags a jump between two attempts that would need an impossible travel speed (typical of GPS spoofing). */
    private void validateTravel(Ctx ctx, LocalDateTime now) {
        // A demo account is shared by visitors in different cities: compare only with the same device there.
        boolean demo = props.getDemo().isEnabled();
        String device = ctx.req().deviceId();
        attemptRepository.findRecentWithPosition(ctx.user(), PageRequest.of(0, demo ? 50 : 1)).stream()
                .filter(prev -> !demo || java.util.Objects.equals(prev.getDeviceId(), device))
                .findFirst().ifPresent(prev -> {
            // Only the distance both fixes guarantee counts: a coarse fix (e.g. IP-based, ±500 km)
            // says nothing about where the person really was.
            double uncertainty = (prev.getAccuracy() == null ? 0 : prev.getAccuracy()) + ctx.req().accuracy();
            double meters = Math.max(0, GeoUtils.distanceMeters(prev.getLatitude(), prev.getLongitude(),
                    ctx.req().latitude(), ctx.req().longitude()) - uncertainty);
            long seconds = Math.max(1, Duration.between(prev.getCreatedAt(), now).getSeconds());
            double kmh = (meters / 1000.0) / (seconds / 3600.0);
            // ignore small jumps that GPS noise alone can explain
            if (meters > 2000 && kmh > props.getAttendance().getMaxTravelSpeedKmh()) {
                log.warn("Impossible travel for user {}: {} m in {} s ({} km/h)",
                        ctx.user().getId(), Math.round(meters), seconds, Math.round(kmh));
                throw reject(ctx, RejectReason.IMPOSSIBLE_TRAVEL,
                        "Your location changed too fast to be real. If you use a location-faking app, turn it off. Otherwise wait a few minutes and try again.",
                        null, null);
            }
        });
    }

    private void validateDevice(Ctx ctx) {
        if (!props.getAttendance().isEnforceDeviceBinding()) {
            return;
        }
        String bound = ctx.user().getBoundDeviceId();
        String device = ctx.req().deviceId();
        if (device == null || device.isBlank()) {
            throw reject(ctx, RejectReason.DEVICE_MISMATCH, "This device could not be identified.", null, null);
        }
        if (bound != null && !bound.equals(device)) {
            throw reject(ctx, RejectReason.DEVICE_MISMATCH,
                    "Your account is linked to another device. Use your registered device or ask an administrator to reset it.",
                    null, null);
        }
    }

    private OfficeMatch matchOffice(Ctx ctx) {
        List<Location> offices = candidateOffices(ctx.user());
        if (offices.isEmpty()) {
            throw reject(ctx, RejectReason.NO_OFFICE_CONFIGURED,
                    "No office is set up for you yet. Contact your administrator.", null, null);
        }
        CheckInRequest r = ctx.req();
        OfficeMatch nearest = offices.stream()
                .map(l -> new OfficeMatch(l, GeoUtils.distanceMeters(r.latitude(), r.longitude(), l.getLatitude(), l.getLongitude())))
                .min(Comparator.comparingDouble(m -> m.distance() - m.location().getRadius()))
                .orElseThrow();
        if (nearest.distance() > nearest.location().getRadius()) {
            long outside = Math.round(nearest.distance() - nearest.location().getRadius());
            throw reject(ctx, RejectReason.OUTSIDE_GEOFENCE, String.format(
                            "You are outside the office area: %s is %s away (allowed radius %d m, you are %d m outside).",
                            nearest.location().getName(), formatDistance(nearest.distance()),
                            Math.round(nearest.location().getRadius()), outside),
                    nearest, Map.of("metersOutside", outside));
        }
        return nearest;
    }

    private void validateIp(Ctx ctx, OfficeMatch match) {
        Location loc = match.location();
        if (!IpUtils.isAllowed(ctx.ip(), loc.getAllowedIps())) {
            throw reject(ctx, RejectReason.IP_NOT_ALLOWED,
                    "Connect to the office Wi-Fi network for " + loc.getName() + " and try again.", match, null);
        }
    }

    // ------------------------------------------------------------------ helpers

    private List<Location> candidateOffices(User user) {
        Location assigned = user.getAssignedLocation();
        if (assigned != null) {
            return assigned.isActive() ? List.of(assigned) : List.of();
        }
        return locationRepository.findByActiveTrueOrderByName();
    }

    private User loadActiveUser(String userId) {
        User user = userRepository.findWithLocation(userId).orElseThrow(() -> ApiException.notFound("User"));
        if (!user.isActive()) {
            throw ApiException.forbidden(RejectReason.ACCOUNT_INACTIVE.name(), "Your account is not active.");
        }
        return user;
    }

    private AttendanceRejectedException reject(Ctx ctx, RejectReason reason, String message,
                                               OfficeMatch match, Map<String, Object> extra) {
        CheckInRequest r = ctx.req();
        attemptLogger.log(new AttemptLogger.Entry(ctx.user().getId(), ctx.type(), false, reason, message,
                r.latitude(), r.longitude(), r.accuracy(),
                match == null ? null : match.distance(),
                match == null ? null : match.location().getName(),
                r.deviceId(), ctx.ip()));
        Map<String, Object> details = new HashMap<>();
        if (match != null) {
            details.put("distanceMeters", Math.round(match.distance()));
            details.put("radiusMeters", Math.round(match.location().getRadius()));
            details.put("locationName", match.location().getName());
        }
        if (extra != null) {
            details.putAll(extra);
        }
        return new AttendanceRejectedException(reason, message, details);
    }

    private void logSuccess(Ctx ctx, OfficeMatch match, String message) {
        CheckInRequest r = ctx.req();
        attemptLogger.log(new AttemptLogger.Entry(ctx.user().getId(), ctx.type(), true, null, message,
                r.latitude(), r.longitude(), r.accuracy(),
                match == null ? null : match.distance(),
                match == null ? null : match.location().getName(),
                r.deviceId(), ctx.ip()));
    }

    private static boolean isOnLeave(List<LeaveRequest> leaves, LocalDate d) {
        return leaves.stream().anyMatch(l -> !d.isBefore(l.getStartDate()) && !d.isAfter(l.getEndDate()));
    }

    private static void checkRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw ApiException.badRequest("'from' must be before 'to'");
        }
        if (from.plusDays(400).isBefore(to)) {
            throw ApiException.badRequest("Date range is too large (max ~13 months)");
        }
    }

    private static String formatDistance(double meters) {
        return meters >= 1000 ? String.format("%.1f km", meters / 1000) : Math.round(meters) + " m";
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
