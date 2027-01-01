package com.tenpearls.contactmanagement.user.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tenpearls.contactmanagement.common.exception.BadRequestException;
import com.tenpearls.contactmanagement.common.exception.ConflictException;
import com.tenpearls.contactmanagement.common.exception.DuplicateResourceException;
import com.tenpearls.contactmanagement.common.exception.ResourceNotFoundException;
import com.tenpearls.contactmanagement.common.util.LoginIdentifiers;
import com.tenpearls.contactmanagement.security.UserPrincipal;
import com.tenpearls.contactmanagement.user.entity.User;
import com.tenpearls.contactmanagement.user.repository.UserRepository;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class UserService implements UserDetailsService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);
    private static final String EMAIL_ALREADY_REGISTERED = "Email is already registered";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User create(String firstName, String lastName, String email, String rawPassword) {
        String loginIdentifier = LoginIdentifiers.normalizeEmail(email);
        if (loginIdentifier == null) {
            throw new BadRequestException("Email is required");
        }

        if (userRepository.existsByLoginIdentifierIgnoreCase(loginIdentifier)) {
            throw new DuplicateResourceException(EMAIL_ALREADY_REGISTERED);
        }

        User user = new User(
                firstName.trim(),
                lastName.trim(),
                loginIdentifier,
                passwordEncoder.encode(rawPassword)
        );

        try {
            User saved = userRepository.saveAndFlush(user);
            log.info("Created user account with id {}", saved.getId());
            return saved;
        } catch (DataIntegrityViolationException ex) {
            if (isLoginIdentifierUniqueViolation(ex)) {
                throw new DuplicateResourceException(EMAIL_ALREADY_REGISTERED);
            }
            throw ex;
        }
    }

    private boolean isLoginIdentifierUniqueViolation(DataIntegrityViolationException ex) {
        Throwable cause = ex.getMostSpecificCause();
        if (!(cause instanceof SQLException sqlException)) {
            return false;
        }

        boolean uniqueViolation = "23505".equals(sqlException.getSQLState())
                || sqlException.getErrorCode() == 2627
                || sqlException.getErrorCode() == 2601;
        if (!uniqueViolation) {
            return false;
        }

        String message = sqlException.getMessage();
        if (message == null) {
            return false;
        }

        String lowerMessage = message.toLowerCase(Locale.ROOT);
        return lowerMessage.contains("uk_app_users_email")
                || (lowerMessage.contains("app_users") && lowerMessage.contains("email"));
    }

    @Transactional(readOnly = true)
    public User getByLoginIdentifier(String loginIdentifier) {
        return findUserByLoginIdentifier(loginIdentifier)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    @Transactional
    public void changePassword(String loginIdentifier, String currentPassword, String newPassword) {
        User user = userRepository.findByLoginIdentifier(loginIdentifier)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        String currentPasswordHash = user.getPasswordHash();

        if (!passwordEncoder.matches(currentPassword, currentPasswordHash)) {
            throw new BadRequestException("Current password is incorrect");
        }

        if (passwordEncoder.matches(newPassword, currentPasswordHash)) {
            throw new BadRequestException("New password must be different from the current password");
        }

        int updated = userRepository.updatePasswordHashIfCurrent(
                user.getId(),
                currentPasswordHash,
                passwordEncoder.encode(newPassword),
                Instant.now(),
                loginIdentifier
        );
        if (updated == 0) {
            throw new ConflictException("Password was changed by another request");
        }

        log.info("Changed password for user {}", user.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String loginIdentifier) throws UsernameNotFoundException {
        User user = findUserByLoginIdentifier(loginIdentifier)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        return new UserPrincipal(user);
    }

    @Transactional(readOnly = true)
    public UserDetails loadUserByTokenSubject(String tokenSubject) {
        if (tokenSubject == null || tokenSubject.isEmpty()) {
            throw new UsernameNotFoundException("User not found");
        }

        User user = userRepository.findByLoginIdentifier(tokenSubject)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        return new UserPrincipal(user);
    }

    private Optional<User> findUserByLoginIdentifier(String loginIdentifier) {
        String normalizedIdentifier = LoginIdentifiers.normalize(loginIdentifier);
        if (normalizedIdentifier == null) {
            return Optional.empty();
        }

        List<User> matches;
        if (LoginIdentifiers.isEmail(normalizedIdentifier)) {
            matches = userRepository.findTop2ByLoginIdentifierIgnoreCase(normalizedIdentifier);
        } else {
            matches = userRepository.findPhoneAccountsByNormalizedNumber(
                    normalizedIdentifier,
                    PageRequest.of(0, 2)
            );
        }

        if (matches.size() > 1) {
            throw new UsernameNotFoundException("Multiple accounts match login identifier");
        }
        return matches.stream().findFirst();
    }
}
