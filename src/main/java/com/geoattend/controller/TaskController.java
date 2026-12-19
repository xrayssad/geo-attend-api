package com.geoattend.controller;

import com.geoattend.dto.request.TaskRequest;
import com.geoattend.dto.response.TaskResponse;
import com.geoattend.security.CurrentUser;
import com.geoattend.service.TaskService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;
    private final Clock clock;

    /** Defaults to the last 7 days. */
    @GetMapping
    public List<TaskResponse> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate today = LocalDate.now(clock);
        return taskService.list(CurrentUser.id(), from != null ? from : today.minusDays(6), to != null ? to : today);
    }

    @PostMapping
    public ResponseEntity<TaskResponse> create(@Valid @RequestBody TaskRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(taskService.create(CurrentUser.id(), request));
    }

    @PostMapping("/{id}/toggle")
    public TaskResponse toggle(@PathVariable String id) {
        return taskService.toggle(CurrentUser.id(), id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        taskService.delete(CurrentUser.id(), id);
        return ResponseEntity.noContent().build();
    }
}
