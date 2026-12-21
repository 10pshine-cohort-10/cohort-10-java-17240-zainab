package com.tenpearls.contactmanagement.user.dto;

import com.tenpearls.contactmanagement.common.validation.MaxUtf8Bytes;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank(message = "Current password is required")
        @MaxUtf8Bytes(value = 72, message = "Current password must be at most 72 UTF-8 bytes")
        String currentPassword,

        @NotBlank(message = "New password is required")
        @Size(min = 8, message = "New password must be at least 8 characters")
        @MaxUtf8Bytes(value = 72, message = "New password must be at most 72 UTF-8 bytes")
        String newPassword
) {
}
