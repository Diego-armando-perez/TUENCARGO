package com.tuencargo.domain.model;

import com.tuencargo.domain.exception.DomainException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Pre-alerta: el cliente avisa un paquete que compró por su cuenta y que
 * llegará a su casillero. Nace en estado PENDIENTE.
 */
public final class PreAlert {

    private static final Pattern TRACKING = Pattern.compile("^[A-Za-z0-9-]{5,60}$");

    private final Long id;
    private final Long userId;
    private final String trackingNumber;
    private final PreAlertCarrier carrier;
    private final String store;
    private final String description;
    private final BigDecimal declaredValueUsd;
    private final BigDecimal weightLb;
    private final LocalDate estimatedArrival;
    private final PreAlertStatus status;
    private final Instant createdAt;

    public PreAlert(Long id, Long userId, String trackingNumber, PreAlertCarrier carrier,
                    String store, String description, BigDecimal declaredValueUsd,
                    BigDecimal weightLb, LocalDate estimatedArrival, PreAlertStatus status,
                    Instant createdAt) {
        this.id = id;
        this.userId = Objects.requireNonNull(userId, "userId");
        this.trackingNumber = normalizeTracking(trackingNumber);
        this.carrier = Objects.requireNonNull(carrier, "carrier");
        this.store = text(store, "tienda", 2, 80);
        this.description = text(description, "descripción", 3, 300);
        this.declaredValueUsd = positiveOrNull(declaredValueUsd, "valor declarado");
        this.weightLb = positiveOrNull(weightLb, "peso");
        this.estimatedArrival = estimatedArrival;
        this.status = Objects.requireNonNull(status, "status");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public static PreAlert create(Long userId, String trackingNumber, PreAlertCarrier carrier,
                                  String store, String description, BigDecimal declaredValueUsd,
                                  BigDecimal weightLb, LocalDate estimatedArrival, Instant now) {
        return new PreAlert(null, userId, trackingNumber, carrier, store, description,
                declaredValueUsd, weightLb, estimatedArrival, PreAlertStatus.PENDIENTE, now);
    }

    public PreAlert withId(Long newId) {
        return new PreAlert(newId, userId, trackingNumber, carrier, store, description,
                declaredValueUsd, weightLb, estimatedArrival, status, createdAt);
    }

    private static String normalizeTracking(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!TRACKING.matcher(normalized).matches()) {
            throw new DomainException("El número de guía no es válido");
        }
        return normalized;
    }

    private static String text(String value, String field, int min, int max) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.length() < min || normalized.length() > max) {
            throw new DomainException("El campo " + field + " debe tener entre " + min
                    + " y " + max + " caracteres");
        }
        return normalized;
    }

    private static BigDecimal positiveOrNull(BigDecimal value, String field) {
        if (value == null) {
            return null;
        }
        if (value.signum() <= 0) {
            throw new DomainException("El " + field + " debe ser mayor que cero");
        }
        return value;
    }

    public Long id() {
        return id;
    }

    public Long userId() {
        return userId;
    }

    public String trackingNumber() {
        return trackingNumber;
    }

    public PreAlertCarrier carrier() {
        return carrier;
    }

    public String store() {
        return store;
    }

    public String description() {
        return description;
    }

    public BigDecimal declaredValueUsd() {
        return declaredValueUsd;
    }

    public BigDecimal weightLb() {
        return weightLb;
    }

    public LocalDate estimatedArrival() {
        return estimatedArrival;
    }

    public PreAlertStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
