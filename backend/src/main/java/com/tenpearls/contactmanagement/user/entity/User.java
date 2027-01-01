package com.tenpearls.contactmanagement.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.tenpearls.contactmanagement.common.audit.AuditableEntity;
import com.tenpearls.contactmanagement.common.util.LoginIdentifiers;

import java.time.Instant;

@Entity
@DynamicUpdate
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

    @Column(name = "email_verified")
    private Boolean emailVerified;

    @Column(name = "verification_token", length = 100)
    private String verificationToken;

    @Column(name = "verification_token_expires_at")
    private Instant verificationTokenExpiresAt;

    @Column(name = "token_version")
    private Integer tokenVersion;

    protected User() {
    }

    public User(String firstName, String lastName, String loginIdentifier, String passwordHash) {
        this(firstName, lastName, loginIdentifier, passwordHash, true);
    }

    public User(String firstName, String lastName, String loginIdentifier, String passwordHash,
                boolean emailVerified) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.loginIdentifier = loginIdentifier;
        this.passwordHash = passwordHash;
        this.emailVerified = emailVerified;
        this.tokenVersion = 0;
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
        return LoginIdentifiers.isEmail(loginIdentifier)
                ? null
                : LoginIdentifiers.normalizePhone(loginIdentifier);
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public boolean isEmailVerified() {
        return !Boolean.FALSE.equals(emailVerified);
    }

    public String getVerificationToken() {
        return verificationToken;
    }

    public Instant getVerificationTokenExpiresAt() {
        return verificationTokenExpiresAt;
    }

    public int getTokenVersion() {
        return tokenVersion == null ? 0 : tokenVersion;
    }

    public void startEmailVerification(String token, Instant expiresAt) {
        this.emailVerified = false;
        this.verificationToken = token;
        this.verificationTokenExpiresAt = expiresAt;
    }

    public void markEmailVerified() {
        this.emailVerified = true;
        this.verificationToken = null;
        this.verificationTokenExpiresAt = null;
    }

    public void incrementTokenVersion() {
        this.tokenVersion = getTokenVersion() + 1;
    }
}
