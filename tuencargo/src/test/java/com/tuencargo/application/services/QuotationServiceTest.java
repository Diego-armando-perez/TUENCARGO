package com.tuencargo.application.services;

import com.tuencargo.application.ports.in.ExchangeRateUseCase;
import com.tuencargo.application.ports.out.QuotationRepositoryPort;
import com.tuencargo.application.ports.out.StoreCatalogPort;
import com.tuencargo.application.ports.out.WarehouseRateRepositoryPort;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.domain.exception.NotFoundException;
import com.tuencargo.domain.model.MoneyBreakdown;
import com.tuencargo.domain.model.PriceOption;
import com.tuencargo.domain.model.Quotation;
import com.tuencargo.domain.model.QuotationStatus;
import com.tuencargo.domain.model.StoreOffer;
import com.tuencargo.domain.model.WarehouseRate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class QuotationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T15:30:00Z");

    private StoreCatalogPort stores;
    private ExchangeRateUseCase exchangeRate;
    private QuotationRepositoryPort quotations;
    private WarehouseRateRepositoryPort rates;
    private QuotationService service;

    @BeforeEach
    void setUp() {
        stores = mock(StoreCatalogPort.class);
        exchangeRate = mock(ExchangeRateUseCase.class);
        quotations = mock(QuotationRepositoryPort.class);
        rates = mock(WarehouseRateRepositoryPort.class);
        service = new QuotationService(stores, exchangeRate, quotations, rates,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void creaCotizacionConVigenciaDe24HorasYDesgloseCalculado() {
        StoreOffer offer = new StoreOffer("Amazon US", "Audífonos", "https://amazon.com/dp/X",
                null, new BigDecimal("100.00"), new BigDecimal("2.0"));
        when(stores.findOffers("https://amazon.com/dp/X")).thenReturn(List.of(offer));
        when(rates.findActive()).thenReturn(List.of(rate()));
        when(exchangeRate.currentUsdToCop()).thenReturn(new BigDecimal("4100"));
        when(quotations.save(any())).thenAnswer(inv -> ((Quotation) inv.getArgument(0)).withId(10L));

        Quotation created = service.create(1L, "  https://amazon.com/dp/X  ");

        assertEquals(10L, created.id());
        assertEquals(new BigDecimal("613390"), created.breakdown().totalCop());
        assertEquals(NOW.plus(Duration.ofHours(24)), created.expiresAt());
        assertEquals(QuotationStatus.VIGENTE, created.status());
    }

    @Test
    void rechazaUrlInvalidaSinOfertasOSinTarifaActiva() {
        assertThrows(DomainException.class, () -> service.create(1L, null));
        assertThrows(DomainException.class, () -> service.create(1L, "ftp://amazon.com/x"));

        when(stores.findOffers("https://amazon.com/nada")).thenReturn(List.of());
        assertThrows(DomainException.class, () -> service.create(1L, "https://amazon.com/nada"));

        StoreOffer offer = new StoreOffer("Amazon US", "Audífonos", "https://amazon.com/dp/X",
                null, new BigDecimal("100.00"), new BigDecimal("2.0"));
        when(stores.findOffers("https://amazon.com/dp/X")).thenReturn(List.of(offer));
        when(rates.findActive()).thenReturn(List.of());
        assertThrows(DomainException.class, () -> service.create(1L, "https://amazon.com/dp/X"));
    }

    @Test
    void obtieneYListaCotizacionesYFallaSiNoExiste() {
        Quotation q = quotation();
        when(quotations.findById(1L)).thenReturn(Optional.of(q));
        when(quotations.findById(99L)).thenReturn(Optional.empty());
        when(quotations.findByUserId(1L)).thenReturn(List.of(q));

        assertEquals(q, service.get(1L));
        assertThrows(NotFoundException.class, () -> service.get(99L));
        assertEquals(1, service.listByUser(1L).size());
    }

    @Test
    void comparaCadaOfertaConSuPropioPesoYPrecioNoConLaCotizacionBase() {
        Quotation base = quotation();
        StoreOffer amazon = new StoreOffer("Amazon US", "Audífonos", "https://amazon.com/dp/X",
                null, new BigDecimal("100.00"), new BigDecimal("2.0"));
        StoreOffer walmart = new StoreOffer("Walmart US", "Audífonos", "https://walmart.com/x",
                null, new BigDecimal("90.00"), new BigDecimal("1.5"));
        when(quotations.findById(1L)).thenReturn(Optional.of(base));
        when(rates.findById(1L)).thenReturn(Optional.of(rate()));
        when(stores.findOffers(base.productUrl())).thenReturn(List.of(amazon, walmart));

        List<PriceOption> options = service.compare(1L);

        assertEquals(2, options.size());
        assertEquals("Walmart US", options.get(0).offer().store());
        assertEquals(new BigDecimal("543840"), options.get(0).breakdown().totalCop());
        assertEquals("Amazon US", options.get(1).offer().store());
        assertEquals(new BigDecimal("613390"), options.get(1).breakdown().totalCop());
        assertEquals(new BigDecimal("369000"), options.get(0).breakdown().productCop());
        assertEquals(new BigDecimal("410000"), options.get(1).breakdown().productCop());
    }

    @Test
    void compareUsaLaTarifaActivaSiLaOriginalFueEliminada() {
        Quotation base = quotation();
        StoreOffer amazon = new StoreOffer("Amazon US", "Audífonos", "https://amazon.com/dp/X",
                null, new BigDecimal("100.00"), new BigDecimal("2.0"));
        when(quotations.findById(1L)).thenReturn(Optional.of(base));
        when(rates.findById(1L)).thenReturn(Optional.empty());
        when(rates.findActive()).thenReturn(List.of(rate()));
        when(stores.findOffers(base.productUrl())).thenReturn(List.of(amazon));

        assertEquals(1, service.compare(1L).size());
    }

    private static Quotation quotation() {
        MoneyBreakdown breakdown = new MoneyBreakdown(new BigDecimal("410000"),
                new BigDecimal("56000"), new BigDecimal("15000"), new BigDecimal("41000"),
                new BigDecimal("91390"), new BigDecimal("613390"));
        return new Quotation(1L, 1L, "https://amazon.com/dp/X", "Amazon US", "Audífonos",
                null, new BigDecimal("100.00"), new BigDecimal("2.0"), new BigDecimal("4100"),
                1L, breakdown, NOW, NOW.plusSeconds(3600), QuotationStatus.VIGENTE);
    }

    private static WarehouseRate rate() {
        return new WarehouseRate(1L, "Estándar", new BigDecimal("28000"), new BigDecimal("15000"),
                new BigDecimal("10"), new BigDecimal("19"), true);
    }
}
