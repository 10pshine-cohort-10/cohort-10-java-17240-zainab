package com.tenpearls.contactmanagement.contact.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(
        name = "contact_phones",
        indexes = @Index(name = "idx_contact_phones_contact", columnList = "contact_id")
)
public class ContactPhone {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "contact_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_contact_phones_contact")
    )
    private Contact contact;

    @JdbcTypeCode(SqlTypes.NVARCHAR)
    @Column(name = "label", nullable = false, length = 50)
    private String label;

    @JdbcTypeCode(SqlTypes.NVARCHAR)
    @Column(name = "phone", nullable = false, length = 20)
    private String phone;

    protected ContactPhone() {
    }

    ContactPhone(String label, String phone) {
        this.label = label;
        this.phone = phone;
    }

    void setContact(Contact contact) {
        this.contact = contact;
    }

    public Long getId() {
        return id;
    }

    public Contact getContact() {
        return contact;
    }

    public String getLabel() {
        return label;
    }

    public String getPhone() {
        return phone;
    }
}
