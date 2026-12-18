package com.tenpearls.contactmanagement.user.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import com.tenpearls.contactmanagement.common.audit.AuditingConfig;
import com.tenpearls.contactmanagement.user.entity.User;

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
}
