package com.tuencargo.domain.model;

import com.tuencargo.domain.exception.DomainException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PreAlertTest {

    private static final Instant NOW = Instant.parse("2026-12-09T15:30:00Z");

    @Test
    void normalizaLaGuiaYComienzaPendiente() {
        PreAlert preAlert = PreAlert.create(1L, " 1z999aa10123456784 ", PreAlertCarrier.UPS,
                " Amazon US ", " Audífonos ", new BigDecimal("100.00"), new BigDecimal("2.0"),
                null, NOW);

        assertEquals("1Z999AA10123456784", preAlert.trackingNumber());
        assertEquals("Amazon US", preAlert.store());
        assertEquals(PreAlertStatus.PENDIENTE, preAlert.status());
        assertEquals(NOW, preAlert.createdAt());
    }

    @Test
    void rechazaGuiaConCaracteresInvalidos() {
        assertThrows(DomainException.class, () -> PreAlert.create(1L, "guía inválida!",
                PreAlertCarrier.UPS, "Amazon US", "Audífonos", null, null, null, NOW));
    }

    @Test
    void rechazaGuiaDemasiadoCorta() {
        assertThrows(DomainException.class, () -> PreAlert.create(1L, "ABC",
                PreAlertCarrier.UPS, "Amazon US", "Audífonos", null, null, null, NOW));
    }

    @Test
    void rechazaValoresNoPositivos() {
        assertThrows(DomainException.class, () -> PreAlert.create(1L, "1Z999AA10123456784",
                PreAlertCarrier.UPS, "Amazon US", "Audífonos", BigDecimal.ZERO, null, null, NOW));
        assertThrows(DomainException.class, () -> PreAlert.create(1L, "1Z999AA10123456784",
                PreAlertCarrier.UPS, "Amazon US", "Audífonos", null,
                new BigDecimal("-1"), null, NOW));
    }

    @Test
    void valorYPesoSonOpcionales() {
        PreAlert preAlert = PreAlert.create(1L, "1Z999AA10123456784", PreAlertCarrier.UPS,
                "Amazon US", "Audífonos", null, null, null, NOW);

        assertNull(preAlert.declaredValueUsd());
        assertNull(preAlert.weightLb());
        assertNull(preAlert.estimatedArrival());
    }
}
