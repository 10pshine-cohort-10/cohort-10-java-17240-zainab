package com.tenpearls.contactmanagement.auth.dto;

import com.tenpearls.contactmanagement.common.validation.MaxUtf8Bytes;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Enter a valid email")
        @Size(max = 255, message = "Email is too long")
        String email,

        @NotBlank(message = "Password is required")
        @MaxUtf8Bytes(value = 72, message = "Password must be at most 72 UTF-8 bytes")
        String password
) {
}
