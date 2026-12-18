package com.tenpearls.contactmanagement.contact.dto;

import com.tenpearls.contactmanagement.contact.entity.Contact;

import java.time.Instant;
import java.util.List;

public record ContactResponse(
        Long id,
        Long version,
        String firstName,
        String lastName,
        String title,
        List<LabeledEmailResponse> emails,
        List<LabeledPhoneResponse> phones,
        Instant createdAt,
        Instant updatedAt
) {

    public static ContactResponse from(Contact contact) {
        return new ContactResponse(
                contact.getId(),
                contact.getVersion(),
                contact.getFirstName(),
                contact.getLastName(),
                contact.getTitle(),
                contact.getEmails().stream().map(LabeledEmailResponse::from).toList(),
                contact.getPhones().stream().map(LabeledPhoneResponse::from).toList(),
                contact.getCreatedAt(),
                contact.getUpdatedAt()
        );
    }
}
