package com.tenpearls.contactmanagement.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final String SECRET = "01234567890123456789012345678901";

    @Test
    void paddedTokenSubjectMatchesOnlyTheExactPaddedUsername() {
        JwtService jwtService = new JwtService(SECRET, 60);
        String token = jwtService.generateToken(" \tjane@example.com\t ");
        UserDetails paddedUser = User.withUsername(" \tjane@example.com\t ")
                .password("hash")
                .roles("USER")
                .build();
        UserDetails unpaddedUser = User.withUsername("jane@example.com")
                .password("hash")
                .roles("USER")
                .build();

        assertThat(jwtService.isTokenValid(token, paddedUser)).isTrue();
        assertThat(jwtService.isTokenValid(token, unpaddedUser)).isFalse();
    }

    @Test
    void unpaddedTokenSubjectDoesNotMatchPaddedUsername() {
        JwtService jwtService = new JwtService(SECRET, 60);
        String token = jwtService.generateToken("jane@example.com");
        UserDetails paddedUser = User.withUsername(" \tjane@example.com\t ")
                .password("hash")
                .roles("USER")
                .build();

        assertThat(jwtService.isTokenValid(token, paddedUser)).isFalse();
    }
}
