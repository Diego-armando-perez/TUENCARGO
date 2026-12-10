package com.tuencargo.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Entidad de dominio: usuario de la plataforma (cliente o administrador).
 * No depende de JPA ni de Spring: la persistencia la adapta la infraestructura.
 */
public final class User {

    private final Long id;
    private final String fullName;
    private final String email;
    private final String passwordHash;
    private final Role role;
    private final String lockerAddress;
    private final Instant createdAt;
    private final boolean emailVerified;
    private final String verificationTokenHash;
    private final Instant verificationTokenExpiresAt;

    public User(Long id, String fullName, String email, String passwordHash, Role role,
                String lockerAddress, Instant createdAt) {
        this(id, fullName, email, passwordHash, role, lockerAddress, createdAt, true, null, null);
    }

    public User(Long id, String fullName, String email, String passwordHash, Role role,
                String lockerAddress, Instant createdAt, boolean emailVerified,
                String verificationTokenHash, Instant verificationTokenExpiresAt) {
        this.id = id;
        this.fullName = Objects.requireNonNull(fullName, "fullName");
        this.email = Objects.requireNonNull(email, "email");
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash");
        this.role = Objects.requireNonNull(role, "role");
        this.lockerAddress = lockerAddress;
        this.createdAt = createdAt == null ? Instant.now() : createdAt;
        this.emailVerified = emailVerified;
        this.verificationTokenHash = verificationTokenHash;
        this.verificationTokenExpiresAt = verificationTokenExpiresAt;
    }

    public static User registered(String fullName, String email, String passwordHash, Role role,
                                  String lockerAddress, Instant createdAt) {
        return new User(null, fullName, email, passwordHash, role, lockerAddress, createdAt);
    }

    /**
     * Cuenta recién creada: queda pendiente de activación por enlace.
     */
    public static User pending(String fullName, String email, String passwordHash, Role role,
                               String lockerAddress, Instant createdAt, String verificationTokenHash,
                               Instant verificationTokenExpiresAt) {
        return new User(null, fullName, email, passwordHash, role, lockerAddress, createdAt,
                false, verificationTokenHash, verificationTokenExpiresAt);
    }

    public User withId(Long newId) {
        return new User(newId, fullName, email, passwordHash, role, lockerAddress, createdAt,
                emailVerified, verificationTokenHash, verificationTokenExpiresAt);
    }

    public User markVerified() {
        return new User(id, fullName, email, passwordHash, role, lockerAddress, createdAt,
                true, null, null);
    }

    public Long id() {
        return id;
    }

    public String fullName() {
        return fullName;
    }

    public String email() {
        return email;
    }

    public String passwordHash() {
        return passwordHash;
    }

    public Role role() {
        return role;
    }

    public String lockerAddress() {
        return lockerAddress;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public boolean emailVerified() {
        return emailVerified;
    }

    public String verificationTokenHash() {
        return verificationTokenHash;
    }

    public Instant verificationTokenExpiresAt() {
        return verificationTokenExpiresAt;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
