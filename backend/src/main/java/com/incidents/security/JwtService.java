package com.incidents.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/**
 * Creates and checks JSON Web Tokens.
 *
 * A token is three base64 parts: header.payload.signature
 *  - payload holds "claims": who the user is (sub), their role, when it was issued and expires
 *  - signature is an HMAC-SHA256 of header+payload using our secret key, so nobody without
 *    the key can forge or edit a token. The server stores no sessions: the token is the proof.
 */
@Service
public class JwtService {

    private static final String ROLE_CLAIM = "role";

    private final SecretKey signingKey;
    private final Duration expiration;

    public JwtService(@Value("${app.jwt.secret}") String base64Secret,
                      @Value("${app.jwt.expiration-minutes}") long expirationMinutes) {
        // HS256 needs a key of at least 256 bits (32 bytes); hmacShaKeyFor throws if it's shorter
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(base64Secret));
        this.expiration = Duration.ofMinutes(expirationMinutes);
    }

    /** Builds a signed token for this user that expires after the configured number of minutes. */
    public String generateToken(String username, String role) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(username)
                .claim(ROLE_CLAIM, role)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expiration)))
                .signWith(signingKey)
                .compact();
    }

    /**
     * Returns the username if the token's signature is valid and it hasn't expired,
     * otherwise empty. Never throws for a bad token.
     */
    public Optional<String> extractValidUsername(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)   // rejects tampered or foreign tokens
                    .build()
                    .parseSignedClaims(token) // also rejects expired tokens
                    .getPayload();
            return Optional.ofNullable(claims.getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public long getExpirationSeconds() {
        return expiration.toSeconds();
    }
}
