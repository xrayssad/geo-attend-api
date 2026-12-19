package com.geoattend.repository;

import com.geoattend.model.AttendanceAttempt;
import com.geoattend.model.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface AttendanceAttemptRepository extends JpaRepository<AttendanceAttempt, String> {

    /**
     * Most recent attempts with coordinates, for impossible-travel detection. Attempts already rejected
     * as impossible travel are skipped so a spoofed fix cannot become the reference point.
     */
    @Query("""
            SELECT a FROM AttendanceAttempt a
            WHERE a.user = :user AND a.latitude IS NOT NULL
              AND (a.reason IS NULL OR a.reason <> com.geoattend.model.enums.RejectReason.IMPOSSIBLE_TRAVEL)
            ORDER BY a.createdAt DESC
            """)
    List<AttendanceAttempt> findRecentWithPosition(@Param("user") User user, Pageable pageable);

    long countBySuccessFalseAndCreatedAtAfter(LocalDateTime after);

    @EntityGraph(attributePaths = "user")
    @Query("""
            SELECT a FROM AttendanceAttempt a
            WHERE a.createdAt >= :from
              AND (:onlyFailed = false OR a.success = false)
              AND (:userId = '' OR a.user.id = :userId)
            ORDER BY a.createdAt DESC
            """)
    List<AttendanceAttempt> search(@Param("from") LocalDateTime from,
                                   @Param("onlyFailed") boolean onlyFailed,
                                   @Param("userId") String userId,
                                   Pageable pageable);
}
