package com.tenpearls.contactmanagement.contact.dto;

import com.tenpearls.contactmanagement.contact.entity.Contact;

import java.time.Instant;

public record ContactSummaryResponse(
        Long id,
        String firstName,
        String lastName,
        String title,
        Instant createdAt
) {

    public static ContactSummaryResponse from(Contact contact) {
        return new ContactSummaryResponse(
                contact.getId(),
                contact.getFirstName(),
                contact.getLastName(),
                contact.getTitle(),
                contact.getCreatedAt()
        );
    }
}
