package com.tenpearls.contactmanagement.user.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.tenpearls.contactmanagement.user.entity.User;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByLoginIdentifier(String loginIdentifier);

    boolean existsByLoginIdentifier(String loginIdentifier);

    @Query("select u from User u where u.loginIdentifier not like '%@%'")
    List<User> findPhoneAccounts();
}
