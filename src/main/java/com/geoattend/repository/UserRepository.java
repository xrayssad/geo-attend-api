package com.geoattend.repository;

import com.geoattend.model.User;
import com.geoattend.model.enums.AccountStatus;
import com.geoattend.model.enums.Role;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, String> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmployeeCode(String employeeCode);

    boolean existsByRole(Role role);

    long countByStatus(AccountStatus status);

    @EntityGraph(attributePaths = "assignedLocation")
    @Query("SELECT u FROM User u WHERE u.status = :status ORDER BY u.fullName")
    List<User> findByStatusWithLocation(@Param("status") AccountStatus status);

    @EntityGraph(attributePaths = "assignedLocation")
    @Query("""
            SELECT u FROM User u
            WHERE (:q = '' OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(u.email) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(u.employeeCode) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(u.department) LIKE LOWER(CONCAT('%', :q, '%')))
              AND (:status IS NULL OR u.status = :status)
            ORDER BY u.createdAt DESC
            """)
    List<User> search(@Param("q") String q, @Param("status") AccountStatus status);

    @Query("SELECT u FROM User u LEFT JOIN FETCH u.assignedLocation WHERE u.id = :id")
    Optional<User> findWithLocation(@Param("id") String id);

    /** Demo only: back-date an account so its seeded history counts in monthly summaries. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE User u SET u.createdAt = :at WHERE u.id = :id AND (u.createdAt IS NULL OR u.createdAt > :at)")
    int backdateCreatedAt(@Param("id") String id, @Param("at") LocalDateTime at);
}
