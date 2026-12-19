package com.geoattend.repository;

import com.geoattend.model.Attendance;
import com.geoattend.model.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface AttendanceRepository extends JpaRepository<Attendance, String> {

    @EntityGraph(attributePaths = "location")
    Optional<Attendance> findByUserAndWorkDate(User user, LocalDate workDate);

    @EntityGraph(attributePaths = "location")
    List<Attendance> findByUserAndWorkDateBetweenOrderByWorkDateDesc(User user, LocalDate from, LocalDate to);

    @EntityGraph(attributePaths = {"user", "location"})
    List<Attendance> findByWorkDate(LocalDate workDate);

    @EntityGraph(attributePaths = {"user", "location"})
    @Query("""
            SELECT a FROM Attendance a
            WHERE a.workDate BETWEEN :from AND :to
              AND (:userId = '' OR a.user.id = :userId)
              AND (:locationId = '' OR a.location.id = :locationId)
            ORDER BY a.workDate DESC, a.checkInTime ASC
            """)
    List<Attendance> report(@Param("from") LocalDate from,
                            @Param("to") LocalDate to,
                            @Param("userId") String userId,
                            @Param("locationId") String locationId);

    @EntityGraph(attributePaths = {"user", "location"})
    @Query("SELECT a FROM Attendance a WHERE a.checkInTime IS NOT NULL AND a.checkOutTime IS NULL AND a.workDate <= :date")
    List<Attendance> findOpenUpTo(@Param("date") LocalDate date);
}
