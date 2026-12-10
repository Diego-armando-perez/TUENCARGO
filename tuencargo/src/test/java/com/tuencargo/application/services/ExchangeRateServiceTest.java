package com.tuencargo.application.services;

import com.tuencargo.application.ports.out.ExchangeRatePort;
import com.tuencargo.application.ports.out.ExchangeRateRepositoryPort;
import com.tuencargo.domain.exception.DomainException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExchangeRateServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T15:30:00Z");

    private ExchangeRatePort source;
    private ExchangeRateRepositoryPort stored;
    private ExchangeRateService service;

    @BeforeEach
    void setUp() {
        source = mock(ExchangeRatePort.class);
        stored = mock(ExchangeRateRepositoryPort.class);
        service = new ExchangeRateService(source, stored, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void usaLaFuenteYGuardaLaUltimaTrmValida() {
        when(source.usdToCop()).thenReturn(new BigDecimal("4200.00"));

        assertEquals(new BigDecimal("4200.00"), service.currentUsdToCop());
        verify(stored).save(new BigDecimal("4200.00"), NOW);
    }

    @Test
    void siLaFuenteFallaUsaLaUltimaTrmGuardada() {
        when(source.usdToCop()).thenThrow(new IllegalStateException("sin red"));
        when(stored.lastRate()).thenReturn(Optional.of(new BigDecimal("3980.50")));

        assertEquals(new BigDecimal("3980.50"), service.currentUsdToCop());
        verify(stored, never()).save(any(), any());
    }

    @Test
    void siLaFuenteFallaYNoHayRespaldoLoReporta() {
        when(source.usdToCop()).thenThrow(new IllegalStateException("sin red"));
        when(stored.lastRate()).thenReturn(Optional.empty());

        assertThrows(DomainException.class, () -> service.currentUsdToCop());
    }

    @Test
    void unaTrmInvalidaTambienActivaElRespaldo() {
        when(source.usdToCop()).thenReturn(BigDecimal.ZERO);
        when(stored.lastRate()).thenReturn(Optional.of(new BigDecimal("4100.00")));

        assertEquals(new BigDecimal("4100.00"), service.currentUsdToCop());
        verify(stored, never()).save(any(), any());
    }

    @Test
    void siNoSePuedeGuardarLaTrmIgualSeUsaLaRecienConsultada() {
        when(source.usdToCop()).thenReturn(new BigDecimal("4300.00"));
        org.mockito.Mockito.doThrow(new IllegalStateException("base ocupada"))
                .when(stored).save(any(), any());

        assertEquals(new BigDecimal("4300.00"), service.currentUsdToCop());
    }
}
