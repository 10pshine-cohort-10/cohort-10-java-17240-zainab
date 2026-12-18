package com.tenpearls.contactmanagement.contact.entity;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.tenpearls.contactmanagement.common.audit.AuditableEntity;
import com.tenpearls.contactmanagement.user.entity.User;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "contacts",
        indexes = @Index(name = "idx_contacts_owner_name", columnList = "user_id,last_name,first_name")
)
public class Contact extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @JdbcTypeCode(SqlTypes.NVARCHAR)
    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @JdbcTypeCode(SqlTypes.NVARCHAR)
    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @JdbcTypeCode(SqlTypes.NVARCHAR)
    @Column(name = "title", length = 100)
    private String title;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_contacts_user")
    )
    private User owner;

    @OneToMany(mappedBy = "contact", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<ContactEmail> emails = new ArrayList<>();

    @OneToMany(mappedBy = "contact", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<ContactPhone> phones = new ArrayList<>();

    protected Contact() {
    }

    public Contact(User owner, String firstName, String lastName, String title) {
        this.owner = owner;
        this.firstName = firstName;
        this.lastName = lastName;
        this.title = title;
    }

    public void updateDetails(String firstName, String lastName, String title) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.title = title;
    }

    /**
     * Marks the contact as modified so the parent row is updated when only child collections change.
     */
    public void markModified() {
        touch();
    }

    public void clearEmails() {
        emails.clear();
    }

    public void clearPhones() {
        phones.clear();
    }

    public void addEmail(String label, String email) {
        ContactEmail contactEmail = new ContactEmail(label, email);
        contactEmail.setContact(this);
        emails.add(contactEmail);
    }

    public void addPhone(String label, String phone) {
        ContactPhone contactPhone = new ContactPhone(label, phone);
        contactPhone.setContact(this);
        phones.add(contactPhone);
    }

    public Long getId() {
        return id;
    }

    public Long getVersion() {
        return version;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getTitle() {
        return title;
    }

    public User getOwner() {
        return owner;
    }

    public List<ContactEmail> getEmails() {
        return emails;
    }

    public List<ContactPhone> getPhones() {
        return phones;
    }
}
