package com.tenpearls.contactmanagement.user.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import com.tenpearls.contactmanagement.common.audit.AuditingConfig;
import com.tenpearls.contactmanagement.user.entity.User;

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
    void findsPhoneAccountsOnly() {
        userRepository.save(new User("Jane", "Doe", "jane@example.com", "hash"));
        userRepository.save(new User("John", "Doe", "+1 (555) 123-4567", "hash"));

        assertThat(userRepository.findPhoneAccounts())
                .extracting(User::getLoginIdentifier)
                .containsExactly("+1 (555) 123-4567");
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
}
