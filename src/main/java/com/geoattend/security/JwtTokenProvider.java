package com.geoattend.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;

/** Creates and validates signed JWT access tokens (jjwt 0.12 API). */
@Slf4j
@Component
public class JwtTokenProvider {

    @Value("${jwt.secret:}")
    private String jwtSecret;

    @Value("${jwt.expiration-ms:43200000}") // default: 12 hours (one working day)
    private long jwtExpirationMs;

    private SecretKey key;

    @PostConstruct
    void init() {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            // dev convenience only: tokens stop working when the app restarts
            log.warn("JWT_SECRET is not set; using a random key for this run. Set JWT_SECRET in any shared deployment.");
            key = Jwts.SIG.HS256.key().build();
        } else {
            key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret));
        }
    }

    public record IssuedToken(String token, Instant expiresAt) {
    }

    public IssuedToken generateToken(String userId, String email, String role) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + jwtExpirationMs);
        String token = Jwts.builder()
                .subject(userId)
                .claim("email", email)
                .claim("role", role)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
        return new IssuedToken(token, expiry.toInstant());
    }

    /** Returns the claims of a valid token, or null if it is invalid or expired. */
    public Claims parseOrNull(String token) {
        try {
            return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        } catch (Exception e) {
            return null;
        }
    }
}
