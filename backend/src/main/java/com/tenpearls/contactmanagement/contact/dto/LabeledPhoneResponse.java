package com.tenpearls.contactmanagement.contact.dto;

import com.tenpearls.contactmanagement.contact.entity.ContactPhone;

public record LabeledPhoneResponse(
        Long id,
        String label,
        String phone
) {

    public static LabeledPhoneResponse from(ContactPhone contactPhone) {
        return new LabeledPhoneResponse(
                contactPhone.getId(),
                contactPhone.getLabel(),
                contactPhone.getPhone()
        );
    }
}
