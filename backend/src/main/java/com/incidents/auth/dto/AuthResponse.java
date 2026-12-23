package com.incidents.auth.dto;

/** Returned after a successful login. The frontend stores the token and sends it as "Authorization: Bearer <token>". */
public record AuthResponse(
        String token,
        String tokenType,
        long expiresInSeconds,
        UserResponse user
) {}
