package com.tenpearls.contactmanagement.user.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.tenpearls.contactmanagement.common.exception.DuplicateResourceException;
import com.tenpearls.contactmanagement.common.exception.ResourceNotFoundException;
import com.tenpearls.contactmanagement.user.entity.User;
import com.tenpearls.contactmanagement.user.repository.UserRepository;

import java.sql.SQLException;
import java.util.Locale;

@Service
public class UserService implements UserDetailsService {

    private static final String EMAIL_ALREADY_REGISTERED = "Email is already registered";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User create(String firstName, String lastName, String email, String rawPassword) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException(EMAIL_ALREADY_REGISTERED);
        }

        User user = new User(firstName.trim(), lastName.trim(), email, passwordEncoder.encode(rawPassword));
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            if (isEmailUniqueViolation(ex)) {
                throw new DuplicateResourceException(EMAIL_ALREADY_REGISTERED);
            }
            throw ex;
        }
    }

    private boolean isEmailUniqueViolation(DataIntegrityViolationException ex) {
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
    public User getByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        return org.springframework.security.core.userdetails.User
                .withUsername(user.getEmail())
                .password(user.getPasswordHash())
                .authorities("ROLE_USER")
                .build();
    }
}
