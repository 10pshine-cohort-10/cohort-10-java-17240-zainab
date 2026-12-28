package com.tenpearls.contactmanagement.contact.dto;

import com.tenpearls.contactmanagement.contact.entity.ContactEmail;

public record LabeledEmailResponse(
        Long id,
        String label,
        String email
) {

    public static LabeledEmailResponse from(ContactEmail contactEmail) {
        return new LabeledEmailResponse(
                contactEmail.getId(),
                contactEmail.getLabel(),
                contactEmail.getEmail()
        );
    }
}
