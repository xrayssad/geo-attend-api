package com.geoattend.dto.response;

import com.geoattend.model.Task;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record TaskResponse(String id, String content, LocalDate taskDate, String status,
                           LocalDateTime completedAt, LocalDateTime createdAt) {
    public static TaskResponse from(Task t) {
        return new TaskResponse(t.getId(), t.getContent(), t.getTaskDate(), t.getStatus().name(),
                t.getCompletedAt(), t.getCreatedAt());
    }
}
