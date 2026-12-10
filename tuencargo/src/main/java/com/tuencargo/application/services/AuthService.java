package com.tuencargo.application.services;

import com.tuencargo.application.ports.in.AuthUseCase;
import com.tuencargo.application.ports.in.NotificationUseCase;
import com.tuencargo.application.ports.out.PasswordHasherPort;
import com.tuencargo.application.ports.out.UserRepositoryPort;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.domain.exception.NotFoundException;
import com.tuencargo.domain.model.Role;
import com.tuencargo.domain.model.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Servicio de aplicación: registro de clientes con contraseña hasheada (BCrypt),
 * activación por enlace de un solo uso y asignación del casillero internacional.
 */
@Service
public class AuthService implements AuthUseCase {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Duration TOKEN_TTL = Duration.ofHours(24);

    private final UserRepositoryPort users;
    private final PasswordHasherPort hasher;
    private final NotificationUseCase notifications;
    private final Clock clock;
    private final String baseUrl;
    private final SecureRandom random = new SecureRandom();

    public AuthService(UserRepositoryPort users, PasswordHasherPort hasher,
                       NotificationUseCase notifications, Clock clock,
                       @Value("${tuencargo.app.base-url:http://localhost:8080}") String baseUrl) {
        this.users = users;
        this.hasher = hasher;
        this.notifications = notifications;
        this.clock = clock;
        this.baseUrl = baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @Override
    public Registration register(String fullName, String email, String rawPassword) {
        String name = safeTrim(fullName);
        String normalizedEmail = safeTrim(email).toLowerCase(Locale.ROOT);
        if (name.length() < 3) {
            throw new DomainException("Escribe tu nombre completo");
        }
        if (!EMAIL.matcher(normalizedEmail).matches()) {
            throw new DomainException("El correo electrónico no es válido");
        }
        if (rawPassword == null || rawPassword.length() < 8) {
            throw new DomainException("La contraseña debe tener al menos 8 caracteres");
        }
        if (users.findByEmail(normalizedEmail).isPresent()) {
            throw new DomainException("Ya existe una cuenta registrada con ese correo");
        }
        Instant now = clock.instant();
        String token = newToken();
        User user = User.pending(name, normalizedEmail, hasher.hash(rawPassword), Role.USER,
                buildLockerAddress(name), now, hash(token), now.plus(TOKEN_TTL));
        User saved = users.save(user);
        String link = baseUrl + "/verify?token=" + token;
        notifications.notifyUser(saved.id(), saved.email(), "Activa tu cuenta de TuEncargo",
                "Hola " + saved.fullName() + ". Activa tu cuenta abriendo este enlace: " + link
                        + " (válido por 24 horas).", "CUENTA");
        return new Registration(saved, token);
    }

    @Override
    public User verify(String verificationToken) {
        String token = safeTrim(verificationToken);
        if (token.isEmpty()) {
            throw new DomainException("El enlace de activación no es válido");
        }
        User user = users.findByVerificationTokenHash(hash(token))
                .orElseThrow(() -> new DomainException("El enlace de activación no es válido"));
        Instant expiresAt = user.verificationTokenExpiresAt();
        if (expiresAt == null || clock.instant().isAfter(expiresAt)) {
            throw new DomainException("El enlace de activación venció. Regístrate de nuevo.");
        }
        return users.save(user.markVerified());
    }

    @Override
    public User getByEmail(String email) {
        return users.findByEmail(safeTrim(email).toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 no disponible", ex);
        }
    }

    private String buildLockerAddress(String fullName) {
        String code = UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
        return "TU-" + code + ", 8500 NW 36th St Suite " + code + ", Miami, FL 33166, USA"
                + " (a nombre de " + fullName + ")";
    }

    private String safeTrim(String value) {
        return value == null ? "" : value.trim();
    }
}
