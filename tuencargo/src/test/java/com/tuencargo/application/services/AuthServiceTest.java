package com.tuencargo.application.services;

import com.tuencargo.application.ports.in.AuthUseCase;
import com.tuencargo.application.ports.in.NotificationUseCase;
import com.tuencargo.application.ports.out.PasswordHasherPort;
import com.tuencargo.application.ports.out.UserRepositoryPort;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.domain.model.Role;
import com.tuencargo.domain.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T15:30:00Z");
    private static final String BASE_URL = "https://app.tuencargo.test";

    private UserRepositoryPort users;
    private PasswordHasherPort hasher;
    private NotificationUseCase notifications;
    private AuthService service;

    @BeforeEach
    void setUp() {
        users = mock(UserRepositoryPort.class);
        hasher = mock(PasswordHasherPort.class);
        notifications = mock(NotificationUseCase.class);
        service = new AuthService(users, hasher, notifications, Clock.fixed(NOW, ZoneOffset.UTC),
                BASE_URL);
    }

    @Test
    void registraLaCuentaPendienteYEnviaElEnlaceDeActivacion() {
        when(users.findByEmail("nuevo@tuencargo.test")).thenReturn(Optional.empty());
        when(hasher.hash("Clave123*")).thenReturn("hash");
        when(users.save(any())).thenAnswer(invocation ->
                ((User) invocation.getArgument(0)).withId(4L));

        AuthUseCase.Registration result = service.register("Cliente Nuevo",
                "nuevo@tuencargo.test", "Clave123*");

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertFalse(saved.getValue().emailVerified());
        assertNotNull(saved.getValue().lockerAddress());
        assertTrue(saved.getValue().lockerAddress().matches(
                "^TU-([A-F0-9]{6}), 8500 NW 36th St Suite \\1, Miami, FL 33166, USA \\(a nombre de Cliente Nuevo\\)$"));
        assertEquals(64, saved.getValue().verificationTokenHash().length());
        assertEquals(NOW.plus(Duration.ofHours(24)),
                saved.getValue().verificationTokenExpiresAt());
        assertEquals(4L, result.user().id());
        assertNotNull(result.verificationToken());

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(notifications).notifyUser(eq(4L), eq("nuevo@tuencargo.test"), anyString(),
                body.capture(), eq("CUENTA"));
        assertTrue(body.getValue().contains(BASE_URL + "/verify?token="
                + result.verificationToken()));
    }

    @Test
    void activaLaCuentaConUnTokenValido() {
        String token = "token-de-prueba";
        User pending = pendingUser(hash(token), NOW.plus(Duration.ofHours(1)));
        when(users.findByVerificationTokenHash(hash(token))).thenReturn(Optional.of(pending));
        when(users.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        User verified = service.verify(token);

        assertTrue(verified.emailVerified());
        assertNull(verified.verificationTokenHash());
        assertNull(verified.verificationTokenExpiresAt());
    }

    @Test
    void rechazaUnTokenVencido() {
        String token = "token-vencido";
        when(users.findByVerificationTokenHash(hash(token))).thenReturn(Optional.of(
                pendingUser(hash(token), NOW.minus(Duration.ofMinutes(1)))));

        assertThrows(DomainException.class, () -> service.verify(token));
    }

    @Test
    void rechazaUnTokenDesconocido() {
        when(users.findByVerificationTokenHash(anyString())).thenReturn(Optional.empty());

        assertThrows(DomainException.class, () -> service.verify("no-existe"));
        assertThrows(DomainException.class, () -> service.verify(" "));
    }

    @Test
    void rechazaDatosInvalidosOCorreoDuplicadoAlRegistrar() {
        assertThrows(DomainException.class, () -> service.register("Ab", "a@b.co", "Clave123*"));
        assertThrows(DomainException.class, () -> service.register(null, "a@b.co", "Clave123*"));
        assertThrows(DomainException.class, () -> service.register("Ana Lopez", "invalido", "Clave123*"));
        assertThrows(DomainException.class, () -> service.register("Ana Lopez", "a@b.co", "corta"));
        assertThrows(DomainException.class, () -> service.register("Ana Lopez", "a@b.co", null));

        when(users.findByEmail("dup@tuencargo.test")).thenReturn(Optional.of(
                User.registered("Otro", "dup@tuencargo.test", "hash", Role.USER, null, NOW)));
        assertThrows(DomainException.class,
                () -> service.register("Ana Lopez", "DUP@tuencargo.test", "Clave123*"));
    }

    @Test
    void buscaUsuarioPorCorreoOFallaConNotFound() {
        User user = User.registered("Ana Lopez", "ana@tuencargo.test", "hash", Role.USER, null, NOW);
        when(users.findByEmail("ana@tuencargo.test")).thenReturn(Optional.of(user));
        when(users.findByEmail("nadie@tuencargo.test")).thenReturn(Optional.empty());

        assertEquals(user, service.getByEmail("  ANA@tuencargo.test "));
        assertThrows(com.tuencargo.domain.exception.NotFoundException.class,
                () -> service.getByEmail("nadie@tuencargo.test"));

        AuthService trailingSlash = new AuthService(users, hasher, notifications,
                Clock.fixed(NOW, ZoneOffset.UTC), BASE_URL + "/");
        assertEquals(user, trailingSlash.getByEmail("ana@tuencargo.test"));
    }

    private static User pendingUser(String tokenHash, Instant expiresAt) {
        return User.pending("Cliente Nuevo", "nuevo@tuencargo.test", "hash", Role.USER, null,
                NOW, tokenHash, expiresAt);
    }

    private static String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
