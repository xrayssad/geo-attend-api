package com.geoattend.controller;

import com.geoattend.dto.request.LeaveCreateRequest;
import com.geoattend.dto.response.LeaveResponse;
import com.geoattend.security.CurrentUser;
import com.geoattend.service.LeaveService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/leaves")
@RequiredArgsConstructor
public class LeaveController {

    private final LeaveService leaveService;

    @GetMapping
    public List<LeaveResponse> mine() {
        return leaveService.mine(CurrentUser.id());
    }

    @PostMapping
    public ResponseEntity<LeaveResponse> create(@Valid @RequestBody LeaveCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(leaveService.create(CurrentUser.id(), request));
    }

    @PostMapping("/{id}/cancel")
    public LeaveResponse cancel(@PathVariable String id) {
        return leaveService.cancel(CurrentUser.id(), id);
    }
}
