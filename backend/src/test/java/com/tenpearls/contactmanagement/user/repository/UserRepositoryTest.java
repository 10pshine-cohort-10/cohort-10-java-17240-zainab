package com.tenpearls.contactmanagement.user.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import com.tenpearls.contactmanagement.common.audit.AuditingConfig;
import com.tenpearls.contactmanagement.user.entity.User;

import java.time.Instant;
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
    void existsByLoginIdentifierReturnsFalseWhenMissing() {
        assertThat(userRepository.existsByLoginIdentifier("missing@example.com")).isFalse();
    }

    @Test
    void rejectsDuplicateLoginIdentifier() {
        userRepository.saveAndFlush(new User("Jane", "Doe", "jane@example.com", "hash"));

        assertThatThrownBy(() -> userRepository.saveAndFlush(
                new User("John", "Doe", "jane@example.com", "hash")
        )).isInstanceOf(DataIntegrityViolationException.class);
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
