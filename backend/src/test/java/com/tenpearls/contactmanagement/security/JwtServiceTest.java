package com.tenpearls.contactmanagement.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final String SECRET = "01234567890123456789012345678901";

    @Test
    void acceptsTokenSubjectWithSurroundingWhitespace() {
        JwtService jwtService = new JwtService(SECRET, 60);
        String token = jwtService.generateToken(" \tjane@example.com\t ");
        UserDetails userDetails = User.withUsername("jane@example.com")
                .password("hash")
                .roles("USER")
                .build();

        assertThat(jwtService.isTokenValid(token, userDetails)).isTrue();
    }
}
