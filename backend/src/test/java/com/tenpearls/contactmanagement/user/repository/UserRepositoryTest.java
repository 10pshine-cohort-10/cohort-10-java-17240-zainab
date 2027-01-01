package com.tenpearls.contactmanagement.user.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import com.tenpearls.contactmanagement.common.audit.AuditingConfig;
import com.tenpearls.contactmanagement.user.entity.User;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(AuditingConfig.class)
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void findsEmailUserByLoginIdentifier() {
        userRepository.save(new User("Jane", "Doe", "jane@example.com", "hash"));

        Optional<User> found = userRepository.findByLoginIdentifier("jane@example.com");

        assertThat(found).isPresent();
        assertThat(found.get().getEmail()).isEqualTo("jane@example.com");
        assertThat(found.get().getPhone()).isNull();
    }

    @Test
    void findsPhoneUserByLoginIdentifier() {
        userRepository.save(new User("Jane", "Doe", "+15551234567", "hash"));

        Optional<User> found = userRepository.findByLoginIdentifier("+15551234567");

        assertThat(found).isPresent();
        assertThat(found.get().getPhone()).isEqualTo("+15551234567");
        assertThat(found.get().getEmail()).isNull();
    }

    @Test
    void findsLegacyEmailIgnoringCase() {
        userRepository.save(new User("Jane", "Doe", "Jane@Example.COM", "hash"));

        assertThat(userRepository.findTop2ByLoginIdentifierIgnoreCase("jane@example.com"))
                .extracting(User::getLoginIdentifier)
                .containsExactly("Jane@Example.COM");
        assertThat(userRepository.existsByLoginIdentifierIgnoreCase("jane@example.com")).isTrue();
    }

    @Test
    void findsPhoneAccountsByNormalizedNumberWithLimit() {
        userRepository.save(new User("Jane", "Doe", "jane@example.com", "hash"));
        userRepository.save(new User("Jane", "Doe", "+1 (555) 123-4567", "hash"));
        userRepository.save(new User("Jane", "Doe", "+1.555.123.4567", "hash"));
        userRepository.save(new User("Jane", "Doe", "+15551234567", "hash"));

        List<User> found = userRepository.findPhoneAccountsByNormalizedNumber(
                "+15551234567",
                PageRequest.of(0, 2)
        );

        assertThat(found).hasSize(2);
        assertThat(found).extracting(User::getLoginIdentifier)
                .doesNotContain("jane@example.com");
    }

    @Test
    void findsLegacyPhoneAccountWithTabSeparators() {
        userRepository.save(new User("Jane", "Doe", "+1\t(555)\t123-4567", "hash"));

        List<User> found = userRepository.findPhoneAccountsByNormalizedNumber(
                "+15551234567",
                PageRequest.of(0, 2)
        );

        assertThat(found).extracting(User::getLoginIdentifier)
                .containsExactly("+1\t(555)\t123-4567");
    }

    @Test
    void existsByLoginIdentifierIgnoreCaseReturnsFalseWhenMissing() {
        assertThat(userRepository.existsByLoginIdentifierIgnoreCase("missing@example.com")).isFalse();
    }

    @Test
    void rejectsDuplicateLoginIdentifier() {
        userRepository.saveAndFlush(new User("Jane", "Doe", "jane@example.com", "hash"));

        assertThatThrownBy(() -> userRepository.saveAndFlush(
                new User("John", "Doe", "jane@example.com", "hash")
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void incrementTokenVersionUpdatesVersionAndAuditFields() {
        User user = userRepository.saveAndFlush(
                new User("Jane", "Doe", "jane@example.com", "hash")
        );
        Instant updatedAt = Instant.parse("2030-01-01T00:00:00Z");

        int updated = userRepository.incrementTokenVersion(user.getId(), updatedAt, "jane@example.com");

        assertThat(updated).isEqualTo(1);
        User saved = userRepository.findById(user.getId()).orElseThrow();
        assertThat(saved.getTokenVersion()).isEqualTo(1);
        assertThat(saved.getUpdatedAt()).isEqualTo(updatedAt);
        assertThat(saved.getUpdatedBy()).isEqualTo("jane@example.com");
    }

    @Test
    void incrementTokenVersionDoesNotOverwriteNewerVersion() {
        User user = userRepository.saveAndFlush(
                new User("Jane", "Doe", "jane@example.com", "hash")
        );
        Long userId = user.getId();
        Instant firstUpdate = Instant.parse("2030-01-01T00:00:00Z");
        Instant secondUpdate = Instant.parse("2030-01-01T00:00:01Z");

        assertThat(userRepository.incrementTokenVersion(userId, firstUpdate, "jane@example.com"))
                .isEqualTo(1);
        assertThat(userRepository.incrementTokenVersion(userId, secondUpdate, "jane@example.com"))
                .isEqualTo(1);

        User saved = userRepository.findById(userId).orElseThrow();
        assertThat(saved.getTokenVersion()).isEqualTo(2);
        assertThat(saved.getUpdatedAt()).isEqualTo(secondUpdate);
    }

    @Test
    void conditionalPasswordUpdateRejectsStaleHash() {
        User user = userRepository.saveAndFlush(
                new User("Jane", "Doe", "jane@example.com", "old-hash")
        );
        Long userId = user.getId();
        Instant updatedAt = Instant.parse("2030-01-01T00:00:00Z");

        int updated = userRepository.updatePasswordHashIfCurrent(
                userId, "old-hash", "new-hash", updatedAt, "jane@example.com"
        );

        assertThat(updated).isEqualTo(1);
        User saved = userRepository.findById(userId).orElseThrow();
        assertThat(saved.getPasswordHash()).isEqualTo("new-hash");
        assertThat(saved.getUpdatedAt()).isEqualTo(updatedAt);
        assertThat(saved.getUpdatedBy()).isEqualTo("jane@example.com");

        int staleUpdated = userRepository.updatePasswordHashIfCurrent(
                userId,
                "old-hash",
                "other-hash",
                Instant.parse("2030-01-02T00:00:00Z"),
                "other@example.com"
        );

        assertThat(staleUpdated).isZero();
        User unchanged = userRepository.findById(userId).orElseThrow();
        assertThat(unchanged.getPasswordHash()).isEqualTo("new-hash");
        assertThat(unchanged.getUpdatedAt()).isEqualTo(updatedAt);
        assertThat(unchanged.getUpdatedBy()).isEqualTo("jane@example.com");
    }
}
