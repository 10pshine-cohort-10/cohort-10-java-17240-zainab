package com.tenpearls.contactmanagement.auth.dto;

import com.tenpearls.contactmanagement.user.dto.UserResponse;

public record AuthResponse(
        String token,
        String tokenType,
        long expiresInSeconds,
        UserResponse user
) {
}
