package com.tenpearls.contactmanagement.user.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.tenpearls.contactmanagement.common.exception.BadRequestException;
import com.tenpearls.contactmanagement.common.exception.DuplicateResourceException;
import com.tenpearls.contactmanagement.user.entity.User;
import com.tenpearls.contactmanagement.user.repository.UserRepository;
import com.tenpearls.contactmanagement.user.service.UserService;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String EMAIL = "jane@example.com";
    private static final String PASSWORD = "password123";
    private static final String ENCODED_PASSWORD = "encoded-password";

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserService userService;

    @Test
    void sequentialDuplicateEmailUsesSameMessage() {
        when(userRepository.existsByLoginIdentifier(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> userService.create("Jane", "Doe", EMAIL, PASSWORD))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Email is already registered");

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void sqlServerLoginIdentifierUniqueViolationBecomesDuplicateResource() {
        SQLException cause = new SQLException(
                "Violation of UNIQUE KEY constraint 'uk_app_users_email'. "
                        + "Cannot insert duplicate key in object 'dbo.app_users'.",
                "23000",
                2627
        );
        stubSaveFailure(cause);

        assertThatThrownBy(() -> userService.create("Jane", "Doe", EMAIL, PASSWORD))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Email is already registered");
    }

    @Test
    void h2LoginIdentifierUniqueViolationBecomesDuplicateResource() {
        SQLException cause = new SQLException(
                "Unique index or primary key violation: "
                        + "\"UK_APP_USERS_EMAIL_INDEX_1 ON PUBLIC.APP_USERS(EMAIL)\"",
                "23505",
                23505
        );
        stubSaveFailure(cause);

        assertThatThrownBy(() -> userService.create("Jane", "Doe", EMAIL, PASSWORD))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Email is already registered");
    }

    @Test
    void uniqueViolationOnAnotherColumnIsRethrown() {
        DataIntegrityViolationException exception = stubSaveFailure(new SQLException(
                "Violation of UNIQUE KEY constraint 'uk_app_users_username'.",
                "23000",
                2627
        ));

        assertThatThrownBy(() -> userService.create("Jane", "Doe", EMAIL, PASSWORD))
                .isSameAs(exception);
    }

    @Test
    void nonUniqueConstraintFailureIsRethrown() {
        DataIntegrityViolationException exception = stubSaveFailure(new SQLException(
                "Cannot insert the value NULL into column 'email', table 'app_users'.",
                "23000",
                515
        ));

        assertThatThrownBy(() -> userService.create("Jane", "Doe", EMAIL, PASSWORD))
                .isSameAs(exception);
    }

    @Test
    void lookupMatchesLegacyUnnormalizedPhoneAccount() {
        User legacyUser = new User("Jane", "Doe", "+1 (555) 123-4567", ENCODED_PASSWORD);
        when(userRepository.findByLoginIdentifier("+15551234567")).thenReturn(Optional.empty());
        when(userRepository.findPhoneAccounts()).thenReturn(List.of(legacyUser));

        User found = userService.getByLoginIdentifier("+15551234567");

        assertThat(found).isSameAs(legacyUser);
        assertThat(found.getPhone()).isEqualTo("+15551234567");
    }

    @Test
    void rejectsMissingEmail() {
        assertThatThrownBy(() -> userService.create("Jane", "Doe", null, PASSWORD))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Email is required");

        verify(userRepository, never()).existsByLoginIdentifier(anyString());
    }

    @Test
    void rejectsBlankEmail() {
        assertThatThrownBy(() -> userService.create("Jane", "Doe", "   ", PASSWORD))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Email is required");

        verify(userRepository, never()).existsByLoginIdentifier(anyString());
    }

    private DataIntegrityViolationException stubSaveFailure(SQLException cause) {
        when(userRepository.existsByLoginIdentifier(EMAIL)).thenReturn(false);
        when(passwordEncoder.encode(PASSWORD)).thenReturn(ENCODED_PASSWORD);

        DataIntegrityViolationException exception =
                new DataIntegrityViolationException("could not execute statement", cause);
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(exception);
        return exception;
    }
}
