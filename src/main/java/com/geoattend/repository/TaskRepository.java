package com.geoattend.repository;

import com.geoattend.model.Task;
import com.geoattend.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface TaskRepository extends JpaRepository<Task, String> {

    List<Task> findByUserAndTaskDateBetweenOrderByTaskDateDescCreatedAtDesc(User user, LocalDate from, LocalDate to);

    Optional<Task> findByIdAndUser(String id, User user);
}
