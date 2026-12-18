package com.tenpearls.contactmanagement.contact.dto;

import com.tenpearls.contactmanagement.common.util.LoginIdentifiers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LabeledPhoneRequest(
        @NotBlank(message = "Phone label is required")
        @Size(max = 50, message = "Phone label is too long")
        String label,

        @NotBlank(message = "Phone number is required")
        @Pattern(regexp = LoginIdentifiers.PHONE_PATTERN, message = "Enter a valid phone number")
        String phone
) {

    public LabeledPhoneRequest {
        label = trim(label);
        phone = LoginIdentifiers.normalizePhone(phone);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
