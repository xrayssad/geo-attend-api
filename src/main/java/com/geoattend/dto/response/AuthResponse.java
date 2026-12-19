package com.geoattend.dto.response;

import java.time.Instant;

/** token is null when the account still awaits admin approval. */
public record AuthResponse(String token, Instant expiresAt, UserResponse user, String message) {
}
