package com.incidents.security;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain unit test: no Spring context, so it runs in milliseconds. */
class JwtServiceTest {

    private static final String SECRET =
            Base64.getEncoder().encodeToString("a-test-secret-that-is-at-least-32-bytes-long".getBytes());
    private static final String OTHER_SECRET =
            Base64.getEncoder().encodeToString("a-completely-different-secret-of-32-plus-bytes".getBytes());

    private final JwtService jwtService = new JwtService(SECRET, 60);

    @Test
    void generatedTokenReturnsItsUsername() {
        String token = jwtService.generateToken("officer1", "OFFICER");

        assertThat(jwtService.extractValidUsername(token)).contains("officer1");
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = jwtService.generateToken("officer1", "OFFICER");
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThat(jwtService.extractValidUsername(tampered)).isEmpty();
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String foreignToken = new JwtService(OTHER_SECRET, 60).generateToken("admin", "ADMIN");

        assertThat(jwtService.extractValidUsername(foreignToken)).isEmpty();
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService alreadyExpired = new JwtService(SECRET, -1); // expires one minute in the past
        String token = alreadyExpired.generateToken("officer1", "OFFICER");

        assertThat(jwtService.extractValidUsername(token)).isEmpty();
    }

    @Test
    void garbageIsRejected() {
        assertThat(jwtService.extractValidUsername("not-a-jwt")).isEmpty();
        assertThat(jwtService.extractValidUsername("")).isEmpty();
    }
}
