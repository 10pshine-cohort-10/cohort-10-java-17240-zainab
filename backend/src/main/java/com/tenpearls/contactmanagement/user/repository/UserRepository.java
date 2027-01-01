package com.tenpearls.contactmanagement.user.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.tenpearls.contactmanagement.user.entity.User;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByLoginIdentifier(String loginIdentifier);

    Optional<User> findByVerificationToken(String verificationToken);

    List<User> findTop2ByLoginIdentifierIgnoreCase(String loginIdentifier);

    boolean existsByLoginIdentifierIgnoreCase(String loginIdentifier);

    @Query("""
            select u from User u
            where replace(replace(replace(replace(replace(replace(
                  u.loginIdentifier, ' ', ''), '\t', ''), '(', ''), ')', ''), '.', ''), '-', '')
                  = :normalizedPhone
            """)
    List<User> findPhoneAccountsByNormalizedNumber(@Param("normalizedPhone") String normalizedPhone,
                                                   Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update User u
            set u.passwordHash = :newPasswordHash,
                u.updatedAt = :updatedAt,
                u.updatedBy = :updatedBy
            where u.id = :userId
              and u.passwordHash = :expectedPasswordHash
            """)
    int updatePasswordHashIfCurrent(@Param("userId") Long userId,
                                    @Param("expectedPasswordHash") String expectedPasswordHash,
                                    @Param("newPasswordHash") String newPasswordHash,
                                    @Param("updatedAt") Instant updatedAt,
                                    @Param("updatedBy") String updatedBy);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update User u
            set u.tokenVersion = coalesce(u.tokenVersion, 0) + 1,
                u.updatedAt = :updatedAt,
                u.updatedBy = :updatedBy
            where u.id = :userId
            """)
    int incrementTokenVersion(@Param("userId") Long userId,
                              @Param("updatedAt") Instant updatedAt,
                              @Param("updatedBy") String updatedBy);
}
