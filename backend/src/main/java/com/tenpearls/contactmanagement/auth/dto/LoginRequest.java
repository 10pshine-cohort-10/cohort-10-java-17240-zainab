package com.tenpearls.contactmanagement.auth.dto;

import com.tenpearls.contactmanagement.common.util.LoginIdentifiers;
import com.tenpearls.contactmanagement.common.validation.MaxUtf8Bytes;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Enter your email or phone number")
        @Size(max = 255, message = "Email or phone number is too long")
        @Pattern(
                regexp = "^[^@\\s]+@[^@\\s]+$|^\\+?[0-9]{7,15}$",
                message = "Enter a valid email or phone number"
        )
        String identifier,

        @NotBlank(message = "Password is required")
        @MaxUtf8Bytes(value = 72, message = "Password must be at most 72 UTF-8 bytes")
        String password
) {

    public LoginRequest {
        identifier = LoginIdentifiers.normalize(identifier);
    }
}
