package com.tenpearls.contactmanagement.auth.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.tenpearls.contactmanagement.common.util.LoginIdentifiers;
import com.tenpearls.contactmanagement.common.validation.MaxUtf8Bytes;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @JsonAlias({"email", "phone"})
        @NotBlank(message = "Enter your email or phone number")
        @Size(max = 255, message = "Email or phone number is too long")
        String identifier,

        @NotBlank(message = "Password is required")
        @MaxUtf8Bytes(value = 72, message = "Password must be at most 72 UTF-8 bytes")
        String password
) {

    public LoginRequest {
        identifier = LoginIdentifiers.normalize(identifier);
    }

    @JsonIgnore
    @Email(message = "Enter a valid email or phone number")
    public String getEmailIdentifier() {
        return LoginIdentifiers.isEmail(identifier) ? identifier : null;
    }

    @JsonIgnore
    @Pattern(regexp = LoginIdentifiers.PHONE_PATTERN, message = "Enter a valid email or phone number")
    public String getPhoneIdentifier() {
        return LoginIdentifiers.isEmail(identifier) ? null : identifier;
    }
}
