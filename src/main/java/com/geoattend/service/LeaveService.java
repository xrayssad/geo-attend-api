package com.geoattend.service;

import com.geoattend.dto.request.LeaveCreateRequest;
import com.geoattend.dto.request.LeaveReviewRequest;
import com.geoattend.dto.response.LeaveResponse;
import com.geoattend.exception.ApiException;
import com.geoattend.model.LeaveRequest;
import com.geoattend.model.User;
import com.geoattend.model.enums.AttendanceStatus;
import com.geoattend.model.enums.LeaveStatus;
import com.geoattend.repository.AttendanceRepository;
import com.geoattend.repository.LeaveRequestRepository;
import com.geoattend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LeaveService {

    /** How far back an employee may file leave (e.g. sick leave filed after returning). */
    private static final int MAX_BACKDATE_DAYS = 30;

    private final LeaveRequestRepository leaveRepository;
    private final UserRepository userRepository;
    private final AttendanceRepository attendanceRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<LeaveResponse> mine(String userId) {
        return leaveRepository.findByUserOrderByStartDateDesc(user(userId)).stream().map(LeaveResponse::from).toList();
    }

    @Transactional
    public LeaveResponse create(String userId, LeaveCreateRequest req) {
        User user = user(userId);
        LocalDate today = LocalDate.now(clock);
        if (req.endDate().isBefore(req.startDate())) {
            throw ApiException.badRequest("End date cannot be before start date");
        }
        if (req.startDate().isBefore(today.minusDays(MAX_BACKDATE_DAYS))) {
            throw ApiException.badRequest("Leave cannot start more than " + MAX_BACKDATE_DAYS + " days in the past");
        }
        if (req.startDate().plusDays(365).isBefore(req.endDate())) {
            throw ApiException.badRequest("Leave cannot be longer than one year");
        }
        if (!leaveRepository.findOverlapping(user, req.startDate(), req.endDate(),
                List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED)).isEmpty()) {
            throw ApiException.conflict("You already have a leave request that overlaps these dates");
        }
        return LeaveResponse.from(leaveRepository.save(LeaveRequest.builder()
                .user(user)
                .type(req.type())
                .startDate(req.startDate())
                .endDate(req.endDate())
                .reason(AuthService.blankToNull(req.reason()))
                .status(LeaveStatus.PENDING)
                .build()));
    }

    @Transactional
    public LeaveResponse cancel(String userId, String leaveId) {
        LeaveRequest l = leaveRepository.findById(leaveId)
                .filter(x -> x.getUser().getId().equals(userId))
                .orElseThrow(() -> ApiException.notFound("Leave request"));
        if (l.getStatus() != LeaveStatus.PENDING) {
            throw ApiException.badRequest("Only pending requests can be cancelled");
        }
        l.setStatus(LeaveStatus.CANCELLED);
        return LeaveResponse.from(l);
    }

    @Transactional(readOnly = true)
    public List<LeaveResponse> all(LeaveStatus status) {
        return leaveRepository.findAllByStatus(status).stream().map(LeaveResponse::from).toList();
    }

    @Transactional
    public LeaveResponse review(String reviewerId, String leaveId, LeaveReviewRequest req) {
        LeaveRequest l = leaveRepository.findById(leaveId).orElseThrow(() -> ApiException.notFound("Leave request"));
        if (l.getStatus() != LeaveStatus.PENDING) {
            throw ApiException.badRequest("This request has already been " + l.getStatus().name().toLowerCase());
        }
        if (l.getUser().getId().equals(reviewerId)) {
            throw ApiException.forbidden("SELF_REVIEW", "You cannot approve your own leave request");
        }
        l.setStatus(req.approve() ? LeaveStatus.APPROVED : LeaveStatus.REJECTED);
        l.setReviewedBy(userRepository.getReferenceById(reviewerId));
        l.setReviewNote(AuthService.blankToNull(req.note()));
        l.setReviewedAt(LocalDateTime.now(clock));

        if (req.approve()) {
            // Days already closed as ABSENT inside the approved range become ON_LEAVE.
            attendanceRepository.findByUserAndWorkDateBetweenOrderByWorkDateDesc(l.getUser(), l.getStartDate(), l.getEndDate())
                    .stream()
                    .filter(a -> a.getStatus() == AttendanceStatus.ABSENT)
                    .forEach(a -> a.setStatus(AttendanceStatus.ON_LEAVE));
        }
        return LeaveResponse.from(l);
    }

    private User user(String userId) {
        return userRepository.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
    }
}
