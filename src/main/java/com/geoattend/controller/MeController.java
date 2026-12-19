package com.geoattend.controller;

import com.geoattend.dto.request.ChangePasswordRequest;
import com.geoattend.dto.request.ProfileUpdateRequest;
import com.geoattend.dto.response.HolidayResponse;
import com.geoattend.dto.response.UserResponse;
import com.geoattend.security.CurrentUser;
import com.geoattend.service.HolidayService;
import com.geoattend.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class MeController {

    private final UserService userService;
    private final HolidayService holidayService;

    @GetMapping("/me")
    public UserResponse me() {
        return userService.me(CurrentUser.id());
    }

    @PutMapping("/me")
    public UserResponse updateProfile(@Valid @RequestBody ProfileUpdateRequest request) {
        return userService.updateProfile(CurrentUser.id(), request);
    }

    @PutMapping("/me/password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(CurrentUser.id(), request);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/holidays")
    public List<HolidayResponse> holidays() {
        return holidayService.all();
    }
}
