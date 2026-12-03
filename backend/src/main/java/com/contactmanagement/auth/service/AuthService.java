package com.contactmanagement.auth.service;

import com.contactmanagement.auth.dto.AuthResponse;
import com.contactmanagement.auth.dto.LoginRequest;
import com.contactmanagement.auth.dto.SignupRequest;
import com.contactmanagement.security.JwtService;
import com.contactmanagement.user.dto.UserResponse;
import com.contactmanagement.user.entity.User;
import com.contactmanagement.user.service.UserService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserService userService;
    private final JwtService jwtService;

    public AuthService(AuthenticationManager authenticationManager,
                       UserService userService,
                       JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.userService = userService;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse signup(SignupRequest request) {
        User user = userService.create(
                request.firstName(),
                request.lastName(),
                normalizeEmail(request.email()),
                request.password()
        );

        return createAuthResponse(user);
    }

    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, request.password())
        );

        return createAuthResponse(userService.getByEmail(email));
    }

    private AuthResponse createAuthResponse(User user) {
        String token = jwtService.generateToken(user.getEmail());
        return new AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(), UserResponse.from(user));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
