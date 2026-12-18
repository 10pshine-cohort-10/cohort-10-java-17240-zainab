package com.tenpearls.contactmanagement.auth.dto;

import com.tenpearls.contactmanagement.common.util.LoginIdentifiers;
import com.tenpearls.contactmanagement.common.validation.MaxUtf8Bytes;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotBlank(message = "First name is required")
        @Size(max = 100, message = "First name is too long")
        String firstName,

        @NotBlank(message = "Last name is required")
        @Size(max = 100, message = "Last name is too long")
        String lastName,

        @Email(message = "Enter a valid email")
        @Size(max = 255, message = "Email is too long")
        String email,

        @Pattern(regexp = LoginIdentifiers.PHONE_PATTERN, message = "Enter a valid phone number")
        String phone,

        @NotBlank(message = "Password is required")
        @Size(min = 8, message = "Password must be at least 8 characters")
        @MaxUtf8Bytes(value = 72, message = "Password must be at most 72 UTF-8 bytes")
        String password
) {

    public SignupRequest {
        email = LoginIdentifiers.normalizeEmail(email);
        phone = LoginIdentifiers.normalizePhone(phone);
    }

    @AssertTrue(message = "Enter either an email or a phone number")
    public boolean isLoginIdentifierProvided() {
        return (email != null) ^ (phone != null);
    }
}
