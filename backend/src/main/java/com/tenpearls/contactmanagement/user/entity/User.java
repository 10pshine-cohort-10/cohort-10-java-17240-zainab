package com.tenpearls.contactmanagement.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.tenpearls.contactmanagement.common.audit.AuditableEntity;
import com.tenpearls.contactmanagement.common.util.LoginIdentifiers;

@Entity
@Table(
        name = "app_users",
        uniqueConstraints = @UniqueConstraint(name = "uk_app_users_email", columnNames = "email")
)
public class User extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.NVARCHAR)
    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @JdbcTypeCode(SqlTypes.NVARCHAR)
    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    /**
     * Stores the login identifier, which is either an email address or a phone number.
     * The column keeps its original name so existing databases continue to work.
     */
    @JdbcTypeCode(SqlTypes.NVARCHAR)
    @Column(name = "email", nullable = false, length = 255)
    private String loginIdentifier;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    protected User() {
    }

    public User(String firstName, String lastName, String loginIdentifier, String passwordHash) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.loginIdentifier = loginIdentifier;
        this.passwordHash = passwordHash;
    }

    public Long getId() {
        return id;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getLoginIdentifier() {
        return loginIdentifier;
    }

    public String getEmail() {
        return LoginIdentifiers.isEmail(loginIdentifier) ? loginIdentifier : null;
    }

    public String getPhone() {
        return LoginIdentifiers.isEmail(loginIdentifier) ? null : loginIdentifier;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void updatePasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }
}
