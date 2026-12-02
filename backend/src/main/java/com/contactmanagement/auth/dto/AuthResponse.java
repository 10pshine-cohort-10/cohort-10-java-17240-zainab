package com.contactmanagement.auth.dto;

import com.contactmanagement.user.dto.UserResponse;

public record AuthResponse(
        String token,
        String tokenType,
        long expiresInSeconds,
        UserResponse user
) {
}
