package com.tenpearls.contactmanagement.security;

import com.tenpearls.contactmanagement.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final String SECRET = "01234567890123456789012345678901";

    @Test
    void paddedTokenSubjectMatchesOnlyTheExactPaddedUsername() {
        JwtService jwtService = new JwtService(SECRET, 60);
        String token = jwtService.generateToken(" \tjane@example.com\t ");
        UserDetails paddedUser = org.springframework.security.core.userdetails.User
                .withUsername(" \tjane@example.com\t ")
                .password("hash")
                .roles("USER")
                .build();
        UserDetails unpaddedUser = org.springframework.security.core.userdetails.User
                .withUsername("jane@example.com")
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
        UserDetails paddedUser = org.springframework.security.core.userdetails.User
                .withUsername(" \tjane@example.com\t ")
                .password("hash")
                .roles("USER")
                .build();

        assertThat(jwtService.isTokenValid(token, paddedUser)).isFalse();
    }

    @Test
    void tokenVersionMismatchIsRejected() {
        JwtService jwtService = new JwtService(SECRET, 60);
        User user = new User("Jane", "Doe", "jane@example.com", "hash");
        UserPrincipal principal = new UserPrincipal(user);
        user.incrementTokenVersion();
        String token = jwtService.generateToken("jane@example.com", user.getTokenVersion());

        assertThat(jwtService.isTokenValid(token, principal)).isTrue();
        user.incrementTokenVersion();
        assertThat(jwtService.isTokenValid(token, principal)).isFalse();
    }
}
