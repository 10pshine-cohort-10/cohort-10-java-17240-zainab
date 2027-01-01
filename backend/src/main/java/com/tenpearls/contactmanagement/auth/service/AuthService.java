package com.tenpearls.contactmanagement.auth.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tenpearls.contactmanagement.auth.dto.AuthResponse;
import com.tenpearls.contactmanagement.auth.dto.LoginRequest;
import com.tenpearls.contactmanagement.auth.dto.SignupRequest;
import com.tenpearls.contactmanagement.common.exception.BadRequestException;
import com.tenpearls.contactmanagement.common.exception.ForbiddenException;
import com.tenpearls.contactmanagement.common.util.LoginIdentifiers;
import com.tenpearls.contactmanagement.security.JwtService;
import com.tenpearls.contactmanagement.security.UserPrincipal;
import com.tenpearls.contactmanagement.user.dto.UserResponse;
import com.tenpearls.contactmanagement.user.entity.User;
import com.tenpearls.contactmanagement.user.service.UserService;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final AuthenticationManager authenticationManager;
    private final UserService userService;
    private final JwtService jwtService;
    private final EmailService emailService;

    public AuthService(AuthenticationManager authenticationManager,
                       UserService userService,
                       JwtService jwtService,
                       EmailService emailService) {
        this.authenticationManager = authenticationManager;
        this.userService = userService;
        this.jwtService = jwtService;
        this.emailService = emailService;
    }

    @Transactional
    public AuthResponse signup(SignupRequest request) {
        if (request.email() != null && request.phone() != null) {
            throw new BadRequestException("Provide either an email or a phone number, not both");
        }
        String identifier = request.email() != null ? request.email() : request.phone();
        if (identifier == null) {
            throw new BadRequestException("Email or phone number is required");
        }

        User user = userService.create(
                request.firstName(),
                request.lastName(),
                identifier,
                request.password()
        );

        if (LoginIdentifiers.isEmail(user.getLoginIdentifier()) && !user.isEmailVerified()) {
            emailService.sendVerificationEmail(user.getEmail(), user.getVerificationToken());
            log.info("Sent verification email for user {}", user.getId());
            return null;
        }

        return createAuthResponse(user);
    }

    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.identifier(), request.password())
        );

        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user = principal.getUser();
        if (LoginIdentifiers.isEmail(user.getLoginIdentifier()) && !user.isEmailVerified()) {
            throw new ForbiddenException("Email is not verified");
        }
        log.info("User {} logged in", user.getId());
        return createAuthResponse(user);
    }

    public void verifyEmail(String token) {
        userService.verifyEmail(token);
    }

    @Transactional
    public void resendVerification(String email) {
        userService.resendVerification(email)
                .ifPresent(user -> emailService.sendVerificationEmail(
                        user.getEmail(),
                        user.getVerificationToken()
                ));
    }

    public void logout(String loginIdentifier) {
        userService.logout(loginIdentifier);
    }

    private AuthResponse createAuthResponse(User user) {
        String token = jwtService.generateToken(user.getLoginIdentifier(), user.getTokenVersion());
        return new AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(), UserResponse.from(user));
    }
}
