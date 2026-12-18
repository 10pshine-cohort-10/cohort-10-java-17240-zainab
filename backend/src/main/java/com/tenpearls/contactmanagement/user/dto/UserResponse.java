package com.tenpearls.contactmanagement.user.dto;

import java.time.Instant;

import com.tenpearls.contactmanagement.user.entity.User;

public record UserResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        Instant createdAt
) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getPhone(),
                user.getCreatedAt()
        );
    }
}
