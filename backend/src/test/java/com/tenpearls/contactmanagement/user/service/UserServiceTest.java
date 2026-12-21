package com.tenpearls.contactmanagement.user.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.tenpearls.contactmanagement.common.exception.BadRequestException;
import com.tenpearls.contactmanagement.common.exception.ConflictException;
import com.tenpearls.contactmanagement.common.exception.DuplicateResourceException;
import com.tenpearls.contactmanagement.common.exception.ResourceNotFoundException;
import com.tenpearls.contactmanagement.user.entity.User;
import com.tenpearls.contactmanagement.user.repository.UserRepository;
import com.tenpearls.contactmanagement.user.service.UserService;

import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String EMAIL = "jane@example.com";
    private static final String PHONE = "+15551234567";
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

        assertThatThrownBy(() -> userService.create("Jane", "Doe", EMAIL, null, PASSWORD))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Email is already registered");

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void sequentialDuplicatePhoneUsesSameMessage() {
        when(userRepository.existsByLoginIdentifier(PHONE)).thenReturn(true);

        assertThatThrownBy(() -> userService.create("Jane", "Doe", null, PHONE, PASSWORD))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Phone number is already registered");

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

        assertThatThrownBy(() -> userService.create("Jane", "Doe", EMAIL, null, PASSWORD))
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

        assertThatThrownBy(() -> userService.create("Jane", "Doe", EMAIL, null, PASSWORD))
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

        assertThatThrownBy(() -> userService.create("Jane", "Doe", EMAIL, null, PASSWORD))
                .isSameAs(exception);
    }

    @Test
    void nonUniqueConstraintFailureIsRethrown() {
        DataIntegrityViolationException exception = stubSaveFailure(new SQLException(
                "Cannot insert the value NULL into column 'email', table 'app_users'.",
                "23000",
                515
        ));

        assertThatThrownBy(() -> userService.create("Jane", "Doe", EMAIL, null, PASSWORD))
                .isSameAs(exception);
    }

    @Test
    void rejectsBothEmailAndPhone() {
        assertThatThrownBy(() -> userService.create("Jane", "Doe", EMAIL, PHONE, PASSWORD))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Enter either an email or a phone number");

        verify(userRepository, never()).existsByLoginIdentifier(anyString());
    }

    @Test
    void rejectsMissingEmailAndPhone() {
        assertThatThrownBy(() -> userService.create("Jane", "Doe", null, null, PASSWORD))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Enter either an email or a phone number");

        verify(userRepository, never()).existsByLoginIdentifier(anyString());
    }

    @Test
    void changesPasswordWhenCurrentPasswordMatches() {
        String newPassword = "newPassword123";
        String newEncodedPassword = "new-encoded-password";
        User user = new User("Jane", "Doe", EMAIL, ENCODED_PASSWORD);
        when(userRepository.findByLoginIdentifier(EMAIL)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(PASSWORD, ENCODED_PASSWORD)).thenReturn(true);
        when(passwordEncoder.matches(newPassword, ENCODED_PASSWORD)).thenReturn(false);
        when(passwordEncoder.encode(newPassword)).thenReturn(newEncodedPassword);
        when(userRepository.updatePasswordHashIfCurrent(
                any(), eq(ENCODED_PASSWORD), eq(newEncodedPassword), any(Instant.class), eq(EMAIL)
        )).thenReturn(1);

        userService.changePassword(EMAIL, PASSWORD, newPassword);

        verify(userRepository).updatePasswordHashIfCurrent(
                any(), eq(ENCODED_PASSWORD), eq(newEncodedPassword), any(Instant.class), eq(EMAIL)
        );
    }

    @Test
    void changePasswordRejectsConcurrentCredentialChange() {
        String newPassword = "newPassword123";
        String newEncodedPassword = "new-encoded-password";
        User user = new User("Jane", "Doe", EMAIL, ENCODED_PASSWORD);
        when(userRepository.findByLoginIdentifier(EMAIL)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(PASSWORD, ENCODED_PASSWORD)).thenReturn(true);
        when(passwordEncoder.matches(newPassword, ENCODED_PASSWORD)).thenReturn(false);
        when(passwordEncoder.encode(newPassword)).thenReturn(newEncodedPassword);
        when(userRepository.updatePasswordHashIfCurrent(
                any(), eq(ENCODED_PASSWORD), eq(newEncodedPassword), any(Instant.class), eq(EMAIL)
        )).thenReturn(0);

        assertThatThrownBy(() -> userService.changePassword(EMAIL, PASSWORD, newPassword))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Password was changed by another request");

        verify(userRepository).updatePasswordHashIfCurrent(
                any(), eq(ENCODED_PASSWORD), eq(newEncodedPassword), any(Instant.class), eq(EMAIL)
        );
    }

    @Test
    void changePasswordRejectsIncorrectCurrentPassword() {
        User user = new User("Jane", "Doe", EMAIL, ENCODED_PASSWORD);
        when(userRepository.findByLoginIdentifier(EMAIL)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", ENCODED_PASSWORD)).thenReturn(false);

        assertThatThrownBy(() -> userService.changePassword(EMAIL, "wrong-password", "newPassword123"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Current password is incorrect");

        assertThat(user.getPasswordHash()).isEqualTo(ENCODED_PASSWORD);
        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).updatePasswordHashIfCurrent(
                any(), anyString(), anyString(), any(Instant.class), anyString()
        );
    }

    @Test
    void changePasswordRejectsReusingCurrentPassword() {
        User user = new User("Jane", "Doe", EMAIL, ENCODED_PASSWORD);
        when(userRepository.findByLoginIdentifier(EMAIL)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(PASSWORD, ENCODED_PASSWORD)).thenReturn(true);

        assertThatThrownBy(() -> userService.changePassword(EMAIL, PASSWORD, PASSWORD))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("New password must be different from the current password");

        assertThat(user.getPasswordHash()).isEqualTo(ENCODED_PASSWORD);
        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).updatePasswordHashIfCurrent(
                any(), anyString(), anyString(), any(Instant.class), anyString()
        );
    }

    @Test
    void changePasswordRejectsMissingUser() {
        when(userRepository.findByLoginIdentifier(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.changePassword(EMAIL, PASSWORD, "newPassword123"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User not found");

        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(userRepository, never()).updatePasswordHashIfCurrent(
                any(), anyString(), anyString(), any(Instant.class), anyString()
        );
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
