package com.tenpearls.contactmanagement.contact.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record ContactRequest(
        @NotBlank(message = "First name is required")
        @Size(max = 100, message = "First name is too long")
        String firstName,

        @NotBlank(message = "Last name is required")
        @Size(max = 100, message = "Last name is too long")
        String lastName,

        @Size(max = 100, message = "Title is too long")
        String title,

        @Valid
        @Size(max = 20, message = "A contact can have at most 20 email addresses")
        List<@NotNull(message = "Email entry is required") LabeledEmailRequest> emails,

        @Valid
        @Size(max = 20, message = "A contact can have at most 20 phone numbers")
        List<@NotNull(message = "Phone entry is required") LabeledPhoneRequest> phones,

        Long version
) {

    public ContactRequest {
        firstName = trim(firstName);
        lastName = trim(lastName);
        title = trimToNull(title);
        emails = emails == null
                ? List.of()
                : Collections.unmodifiableList(new ArrayList<>(emails));
        phones = phones == null
                ? List.of()
                : Collections.unmodifiableList(new ArrayList<>(phones));
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
