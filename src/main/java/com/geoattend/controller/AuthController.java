package com.geoattend.controller;

import com.geoattend.config.AppProperties;
import com.geoattend.dto.request.LoginRequest;
import com.geoattend.dto.request.RegisterRequest;
import com.geoattend.dto.response.AuthResponse;
import com.geoattend.service.AuthService;
import com.geoattend.util.IpUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final AppProperties props;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return authService.login(request, IpUtils.clientIp(http, props.getSecurity().isTrustProxy()));
    }
}
