package com.tenpearls.contactmanagement.user.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.tenpearls.contactmanagement.common.exception.BadRequestException;
import com.tenpearls.contactmanagement.common.exception.ConflictException;
import com.tenpearls.contactmanagement.common.exception.DuplicateResourceException;
import com.tenpearls.contactmanagement.common.exception.ResourceNotFoundException;
import com.tenpearls.contactmanagement.security.UserPrincipal;
import com.tenpearls.contactmanagement.user.entity.User;
import com.tenpearls.contactmanagement.user.repository.UserRepository;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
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
        when(userRepository.existsByLoginIdentifierIgnoreCase(EMAIL)).thenReturn(true);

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
        when(userRepository.findPhoneAccountsByNormalizedNumber(eq("+15551234567"), any(Pageable.class)))
                .thenReturn(List.of(legacyUser));

        UserDetails details = userService.loadUserByUsername("+15551234567");

        assertThat(details).isInstanceOf(UserPrincipal.class);
        UserPrincipal principal = (UserPrincipal) details;
        assertThat(principal.getUser()).isSameAs(legacyUser);
        assertThat(principal.getUsername()).isEqualTo("+1 (555) 123-4567");
        assertThat(legacyUser.getPhone()).isEqualTo("+15551234567");
    }

    @Test
    void lookupMatchesLegacyEmailIgnoringCase() {
        User legacyUser = new User("Jane", "Doe", "Jane@Example.COM", ENCODED_PASSWORD);
        when(userRepository.findTop2ByLoginIdentifierIgnoreCase(EMAIL))
                .thenReturn(List.of(legacyUser));

        User found = userService.getByLoginIdentifier("JANE@EXAMPLE.COM");

        assertThat(found).isSameAs(legacyUser);
    }

    @Test
    void rejectsAmbiguousPhoneMatch() {
        User first = new User("Jane", "Doe", "+1 (555) 123-4567", ENCODED_PASSWORD);
        User second = new User("John", "Doe", "+1-555-123-4567", ENCODED_PASSWORD);
        when(userRepository.findPhoneAccountsByNormalizedNumber(eq("+15551234567"), any(Pageable.class)))
                .thenReturn(List.of(first, second));

        assertThatThrownBy(() -> userService.loadUserByUsername("+15551234567"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void tokenSubjectUsesExactMatchBeforeNormalizedLookup() {
        User exactUser = new User("Jane", "Doe", "+1 (555) 123-4567", ENCODED_PASSWORD);
        when(userRepository.findByLoginIdentifier("+1 (555) 123-4567"))
                .thenReturn(Optional.of(exactUser));

        UserDetails details = userService.loadUserByTokenSubject("+1 (555) 123-4567");

        assertThat(details).isInstanceOf(UserPrincipal.class);
        assertThat(((UserPrincipal) details).getUser()).isSameAs(exactUser);
        verify(userRepository, never())
                .findPhoneAccountsByNormalizedNumber(anyString(), any(Pageable.class));
    }

    @Test
    void tokenSubjectMatchesPaddedStoredIdentifierExactly() {
        User paddedUser = new User("Jane", "Doe", " +1 (555) 123-4567 ", ENCODED_PASSWORD);
        when(userRepository.findByLoginIdentifier(" +1 (555) 123-4567 "))
                .thenReturn(Optional.of(paddedUser));

        UserDetails details = userService.loadUserByTokenSubject(" +1 (555) 123-4567 ");

        assertThat(details).isInstanceOf(UserPrincipal.class);
        assertThat(((UserPrincipal) details).getUser()).isSameAs(paddedUser);
    }

    @Test
    void tokenSubjectRejectsWhenExactMatchIsMissing() {
        when(userRepository.findByLoginIdentifier("+15551234567")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.loadUserByTokenSubject("+15551234567"))
                .isInstanceOf(UsernameNotFoundException.class);
        verify(userRepository, never())
                .findPhoneAccountsByNormalizedNumber(anyString(), any(Pageable.class));
    }

    @Test
    void lookupMissUsesBoundedPhoneQuery() {
        when(userRepository.findPhoneAccountsByNormalizedNumber(eq("+15550000000"), any(Pageable.class)))
                .thenReturn(List.of());

        assertThatThrownBy(() -> userService.getByLoginIdentifier("+1 (555) 000-0000"))
                .isInstanceOf(ResourceNotFoundException.class);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(userRepository).findPhoneAccountsByNormalizedNumber(eq("+15550000000"), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(2);
        assertThat(pageable.getValue().getOffset()).isZero();
        verify(userRepository, never()).findAll();
    }

    @Test
    void rejectsMissingEmail() {
        assertThatThrownBy(() -> userService.create("Jane", "Doe", null, PASSWORD))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Email or phone number is required");

        verify(userRepository, never()).existsByLoginIdentifierIgnoreCase(anyString());
    }

    @Test
    void rejectsBlankEmail() {
        assertThatThrownBy(() -> userService.create("Jane", "Doe", "   ", PASSWORD))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Email or phone number is required");

        verify(userRepository, never()).existsByLoginIdentifierIgnoreCase(anyString());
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

    @Test
    void logoutIncrementsTokenVersionWithAtomicUpdate() {
        User user = new User("Jane", "Doe", EMAIL, ENCODED_PASSWORD);
        ReflectionTestUtils.setField(user, "id", 7L);
        when(userRepository.findByLoginIdentifier(EMAIL)).thenReturn(Optional.of(user));

        userService.logout(EMAIL);

        verify(userRepository).incrementTokenVersion(eq(7L), any(Instant.class), eq(EMAIL));
        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void logoutRejectsMissingUser() {
        when(userRepository.findByLoginIdentifier(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.logout(EMAIL))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User not found");

        verify(userRepository, never()).incrementTokenVersion(any(), any(), any());
    }

    @Test
    void createsVerifiedPhoneAccountWithoutVerificationToken() {
        when(userRepository.findPhoneAccountsByNormalizedNumber(eq("+15551234567"), any(Pageable.class)))
                .thenReturn(List.of());
        when(passwordEncoder.encode(PASSWORD)).thenReturn(ENCODED_PASSWORD);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User created = userService.create("Jane", "Doe", "+1 (555) 123-4567", PASSWORD);

        assertThat(created.getLoginIdentifier()).isEqualTo("+15551234567");
        assertThat(created.isEmailVerified()).isTrue();
        assertThat(created.getVerificationToken()).isNull();
    }

    @Test
    void createsUnverifiedEmailAccountWithVerificationToken() {
        when(userRepository.existsByLoginIdentifierIgnoreCase(EMAIL)).thenReturn(false);
        when(passwordEncoder.encode(PASSWORD)).thenReturn(ENCODED_PASSWORD);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User created = userService.create("Jane", "Doe", EMAIL, PASSWORD);

        assertThat(created.isEmailVerified()).isFalse();
        assertThat(created.getVerificationToken()).isNotBlank();
        assertThat(created.getVerificationTokenExpiresAt()).isAfter(Instant.now());
    }

    private DataIntegrityViolationException stubSaveFailure(SQLException cause) {
        when(userRepository.existsByLoginIdentifierIgnoreCase(EMAIL)).thenReturn(false);
        when(passwordEncoder.encode(PASSWORD)).thenReturn(ENCODED_PASSWORD);

        DataIntegrityViolationException exception =
                new DataIntegrityViolationException("could not execute statement", cause);
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(exception);
        return exception;
    }
}
