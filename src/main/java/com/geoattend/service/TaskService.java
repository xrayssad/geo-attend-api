package com.geoattend.service;

import com.geoattend.dto.request.TaskRequest;
import com.geoattend.dto.response.TaskResponse;
import com.geoattend.exception.ApiException;
import com.geoattend.model.Task;
import com.geoattend.model.User;
import com.geoattend.model.enums.TaskStatus;
import com.geoattend.repository.TaskRepository;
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
public class TaskService {

    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<TaskResponse> list(String userId, LocalDate from, LocalDate to) {
        return taskRepository.findByUserAndTaskDateBetweenOrderByTaskDateDescCreatedAtDesc(user(userId), from, to)
                .stream().map(TaskResponse::from).toList();
    }

    @Transactional
    public TaskResponse create(String userId, TaskRequest req) {
        return TaskResponse.from(taskRepository.save(Task.builder()
                .user(user(userId))
                .content(req.content().trim())
                .taskDate(LocalDate.now(clock))
                .status(TaskStatus.PENDING)
                .build()));
    }

    @Transactional
    public TaskResponse toggle(String userId, String taskId) {
        Task t = own(userId, taskId);
        if (t.getStatus() == TaskStatus.COMPLETED) {
            t.setStatus(TaskStatus.PENDING);
            t.setCompletedAt(null);
        } else {
            t.setStatus(TaskStatus.COMPLETED);
            t.setCompletedAt(LocalDateTime.now(clock));
        }
        return TaskResponse.from(t);
    }

    @Transactional
    public void delete(String userId, String taskId) {
        taskRepository.delete(own(userId, taskId));
    }

    private Task own(String userId, String taskId) {
        return taskRepository.findByIdAndUser(taskId, user(userId)).orElseThrow(() -> ApiException.notFound("Task"));
    }

    private User user(String userId) {
        return userRepository.getReferenceById(userId);
    }
}
