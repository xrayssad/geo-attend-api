package com.geoattend.repository;

import com.geoattend.model.LeaveRequest;
import com.geoattend.model.User;
import com.geoattend.model.enums.LeaveStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Repository
public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, String> {

    @EntityGraph(attributePaths = "reviewedBy")
    List<LeaveRequest> findByUserOrderByStartDateDesc(User user);

    @EntityGraph(attributePaths = {"user", "reviewedBy"})
    @Query("SELECT l FROM LeaveRequest l WHERE (:status IS NULL OR l.status = :status) ORDER BY l.createdAt DESC")
    List<LeaveRequest> findAllByStatus(@Param("status") LeaveStatus status);

    long countByStatus(LeaveStatus status);

    /** Leave requests of a user that overlap [from, to] and have one of the given statuses. */
    @Query("""
            SELECT l FROM LeaveRequest l
            WHERE l.user = :user AND l.status IN :statuses
              AND l.startDate <= :to AND l.endDate >= :from
            """)
    List<LeaveRequest> findOverlapping(@Param("user") User user,
                                       @Param("from") LocalDate from,
                                       @Param("to") LocalDate to,
                                       @Param("statuses") Collection<LeaveStatus> statuses);

    /** All approved leave covering the given date (all users). */
    @EntityGraph(attributePaths = "user")
    @Query("SELECT l FROM LeaveRequest l WHERE l.status = 'APPROVED' AND l.startDate <= :date AND l.endDate >= :date")
    List<LeaveRequest> findApprovedOn(@Param("date") LocalDate date);
}
