package com.tenpearls.contactmanagement.user.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.tenpearls.contactmanagement.user.entity.User;

import java.time.Instant;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByLoginIdentifier(String loginIdentifier);

    boolean existsByLoginIdentifier(String loginIdentifier);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update User u
               set u.passwordHash = :newPasswordHash,
                   u.updatedAt = :updatedAt,
                   u.updatedBy = :updatedBy
             where u.id = :userId
               and u.passwordHash = :currentPasswordHash
            """)
    int updatePasswordHashIfCurrent(@Param("userId") Long userId,
                                    @Param("currentPasswordHash") String currentPasswordHash,
                                    @Param("newPasswordHash") String newPasswordHash,
                                    @Param("updatedAt") Instant updatedAt,
                                    @Param("updatedBy") String updatedBy);
}
