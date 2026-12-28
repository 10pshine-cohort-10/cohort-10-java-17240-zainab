package com.tenpearls.contactmanagement.contact.dto;

import com.tenpearls.contactmanagement.common.util.LoginIdentifiers;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LabeledEmailRequest(
        @NotBlank(message = "Email label is required")
        @Size(max = 50, message = "Email label is too long")
        String label,

        @NotBlank(message = "Email is required")
        @Email(message = "Enter a valid email")
        @Size(max = 255, message = "Email is too long")
        String email
) {

    public LabeledEmailRequest {
        label = trim(label);
        email = LoginIdentifiers.normalizeEmail(email);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
