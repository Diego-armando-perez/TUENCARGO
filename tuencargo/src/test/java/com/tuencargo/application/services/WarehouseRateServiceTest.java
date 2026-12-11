package com.tuencargo.application.services;

import com.tuencargo.application.ports.out.WarehouseRateRepositoryPort;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.domain.exception.NotFoundException;
import com.tuencargo.domain.model.WarehouseRate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WarehouseRateServiceTest {

    private WarehouseRateRepositoryPort rates;
    private WarehouseRateService service;

    @BeforeEach
    void setUp() {
        rates = mock(WarehouseRateRepositoryPort.class);
        service = new WarehouseRateService(rates);
    }

    @Test
    void crearTarifaDesactivaLaAnteriorYActivaLaNueva() {
        WarehouseRate previous = rate(1L, "Anterior", true);
        when(rates.findActive()).thenReturn(List.of(previous));
        when(rates.save(any())).thenAnswer(inv -> {
            WarehouseRate r = inv.getArgument(0);
            return r.id() == null ? new WarehouseRate(2L, r.name(), r.pricePerLbCop(),
                    r.handlingFeeCop(), r.serviceFeePercent(), r.taxPercent(), r.active()) : r;
        });

        WarehouseRate created = service.create("  Tarifa 2026  ",
                new BigDecimal("30000"), new BigDecimal("18000"),
                new BigDecimal("10"), new BigDecimal("19"));

        assertEquals(2L, created.id());
        assertEquals("Tarifa 2026", created.name());
        assertTrue(created.active());
        verify(rates).save(argThat(r -> Long.valueOf(1L).equals(r.id()) && !r.active()));
    }

    @Test
    void rechazaParametrosInvalidosAlCrearTarifa() {
        BigDecimal ok = new BigDecimal("10000");
        BigDecimal pct = new BigDecimal("10");

        assertThrows(DomainException.class, () -> service.create("  ", ok, ok, pct, pct));
        assertThrows(DomainException.class, () -> service.create(null, ok, ok, pct, pct));
        assertThrows(DomainException.class, () -> service.create("T", BigDecimal.ZERO, ok, pct, pct));
        assertThrows(DomainException.class, () -> service.create("T", null, ok, pct, pct));
        assertThrows(DomainException.class, () -> service.create("T", ok, new BigDecimal("-1"), pct, pct));
        assertThrows(DomainException.class, () -> service.create("T", ok, ok, new BigDecimal("-1"), pct));
        assertThrows(DomainException.class, () -> service.create("T", ok, ok, new BigDecimal("101"), pct));
        assertThrows(DomainException.class, () -> service.create("T", ok, ok, pct, null));
        assertThrows(DomainException.class, () -> service.create("T", ok, ok, pct, new BigDecimal("100.01")));
        verify(rates, never()).save(any());
    }

    @Test
    void toggleActivaTarifaInactivaYDesactivaLaActual() {
        WarehouseRate active = rate(1L, "Activa", true);
        WarehouseRate inactive = rate(2L, "Inactiva", false);
        when(rates.findById(2L)).thenReturn(Optional.of(inactive));
        when(rates.findActive()).thenReturn(List.of(active));
        when(rates.save(any())).thenAnswer(inv -> inv.getArgument(0));

        WarehouseRate result = service.toggle(2L);

        assertTrue(result.active());
        verify(rates).save(argThat(r -> Long.valueOf(1L).equals(r.id()) && !r.active()));
    }

    @Test
    void toggleActivaTarifaCuandoNoHayNingunaActiva() {
        WarehouseRate inactive = rate(2L, "Inactiva", false);
        when(rates.findById(2L)).thenReturn(Optional.of(inactive));
        when(rates.findActive()).thenReturn(List.of());
        when(rates.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertTrue(service.toggle(2L).active());
    }

    @Test
    void toggleImpideDesactivarLaUnicaTarifaActivaOFallaSiNoExiste() {
        when(rates.findById(1L)).thenReturn(Optional.of(rate(1L, "Activa", true)));
        when(rates.findById(99L)).thenReturn(Optional.empty());

        assertThrows(DomainException.class, () -> service.toggle(1L));
        assertThrows(NotFoundException.class, () -> service.toggle(99L));
    }

    @Test
    void eliminarPermiteTarifaInactivaEImpideEliminarLaActiva() {
        when(rates.findById(1L)).thenReturn(Optional.of(rate(1L, "Activa", true)));
        when(rates.findById(2L)).thenReturn(Optional.of(rate(2L, "Inactiva", false)));
        when(rates.findById(99L)).thenReturn(Optional.empty());

        assertThrows(DomainException.class, () -> service.delete(1L));
        assertThrows(NotFoundException.class, () -> service.delete(99L));
        service.delete(2L);
        verify(rates).deleteById(2L);
    }

    @Test
    void consultaTarifaActivaYListaTodas() {
        WarehouseRate active = rate(1L, "Activa", true);
        when(rates.findActive()).thenReturn(List.of(active)).thenReturn(List.of());
        when(rates.findAll()).thenReturn(List.of(active));

        assertEquals(active, service.activeRate());
        assertThrows(DomainException.class, () -> service.activeRate());
        assertEquals(1, service.listAll().size());
    }

    private static WarehouseRate rate(Long id, String name, boolean active) {
        return new WarehouseRate(id, name, new BigDecimal("28000"), new BigDecimal("15000"),
                new BigDecimal("10"), new BigDecimal("19"), active);
    }
}
