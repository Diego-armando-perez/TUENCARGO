package com.tuencargo;

import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.domain.model.MoneyBreakdown;
import com.tuencargo.domain.model.Order;
import com.tuencargo.domain.model.OrderStatus;
import com.tuencargo.domain.model.PaymentMethod;
import com.tuencargo.domain.model.PreAlertStatus;
import com.tuencargo.domain.model.Quotation;
import com.tuencargo.domain.model.QuotationStatus;
import com.tuencargo.domain.model.Role;
import com.tuencargo.domain.model.StoreOffer;
import com.tuencargo.domain.model.User;
import com.tuencargo.domain.model.WarehouseRate;
import com.tuencargo.domain.service.QuotationCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DomainRulesTest {

    @Test
    void calculaElCostoTotalPuestoEnColombia() {
        StoreOffer offer = new StoreOffer("Amazon US", "Audífonos", "https://amazon.com/dp/X",
                null, new BigDecimal("100.00"), new BigDecimal("2.0"));
        WarehouseRate rate = new WarehouseRate(1L, "Estándar", new BigDecimal("28000"),
                new BigDecimal("15000"), new BigDecimal("10"), new BigDecimal("19"), true);

        MoneyBreakdown result = QuotationCalculator.calculate(offer, rate, new BigDecimal("4100"));

        assertEquals(new BigDecimal("410000"), result.productCop());
        assertEquals(new BigDecimal("56000"), result.freightCop());
        assertEquals(new BigDecimal("15000"), result.handlingCop());
        assertEquals(new BigDecimal("41000"), result.serviceFeeCop());
        assertEquals(new BigDecimal("91390"), result.taxCop());
        assertEquals(new BigDecimal("613390"), result.totalCop());
    }

    @Test
    void rechazaDatosInsuficientesOTrmInvalidaAlCotizar() {
        StoreOffer offer = new StoreOffer("Amazon US", "Audífonos", "https://amazon.com/dp/X",
                null, new BigDecimal("50.00"), new BigDecimal("1.0"));
        WarehouseRate rate = new WarehouseRate(1L, "Estándar", new BigDecimal("28000"),
                new BigDecimal("15000"), new BigDecimal("10"), new BigDecimal("19"), true);

        assertThrows(DomainException.class, () -> QuotationCalculator.calculate(null, rate, new BigDecimal("4100")));
        assertThrows(DomainException.class, () -> QuotationCalculator.calculate(offer, null, new BigDecimal("4100")));
        assertThrows(DomainException.class, () -> QuotationCalculator.calculate(offer, rate, null));
        assertThrows(DomainException.class, () -> QuotationCalculator.calculate(offer, rate, BigDecimal.ZERO));
        assertThrows(DomainException.class, () -> QuotationCalculator.calculate(offer, rate, new BigDecimal("-100")));
    }

    @Test
    void respetaLaMaquinaDeEstadosDelPedido() {
        Order order = crearPedido();
        assertTrue(order.isPayable());

        Order paid = order.changeStatus(OrderStatus.COMPRADO, "Pago aprobado", Instant.now());
        assertEquals(OrderStatus.COMPRADO, paid.status());
        assertFalse(paid.isPayable());
        assertEquals(1, paid.events().size());

        assertThrows(DomainException.class,
                () -> order.changeStatus(OrderStatus.ENTREGADO, "Salto inválido", Instant.now()));
    }

    @Test
    void elSeguimientoIncluyeLaEtapaDeAduanaYEstadosTerminales() {
        assertTrue(OrderStatus.COMPRADO.canTransitionTo(OrderStatus.EN_BODEGA));
        assertTrue(OrderStatus.EN_BODEGA.canTransitionTo(OrderStatus.EN_TRANSITO));
        assertTrue(OrderStatus.EN_TRANSITO.canTransitionTo(OrderStatus.EN_ADUANA));
        assertTrue(OrderStatus.EN_ADUANA.canTransitionTo(OrderStatus.ENTREGADO));
        assertTrue(OrderStatus.ENTREGADO.allowedTransitions().isEmpty());
        assertTrue(OrderStatus.CANCELADO.allowedTransitions().isEmpty());

        assertEquals(OrderStatus.EN_BODEGA, OrderStatus.COMPRADO.nextLogisticStatus());
        assertEquals(OrderStatus.EN_TRANSITO, OrderStatus.EN_BODEGA.nextLogisticStatus());
        assertEquals(OrderStatus.EN_ADUANA, OrderStatus.EN_TRANSITO.nextLogisticStatus());
        assertEquals(OrderStatus.ENTREGADO, OrderStatus.EN_ADUANA.nextLogisticStatus());
        assertNull(OrderStatus.PENDIENTE_PAGO.nextLogisticStatus());
        assertNull(OrderStatus.ENTREGADO.nextLogisticStatus());
        assertNull(OrderStatus.CANCELADO.nextLogisticStatus());

        for (OrderStatus status : OrderStatus.values()) {
            assertFalse(status.label().isBlank());
        }
        assertEquals("En aduana", OrderStatus.EN_ADUANA.label());
        assertThrows(DomainException.class, () -> {
            Order order = crearPedido();
            order.changeStatus(OrderStatus.EN_ADUANA, "Salto inválido", Instant.now());
        });
    }

    @Test
    void elPesoRealSoloSeRegistraAntesDelDespachoYConValorPositivo() {
        MoneyBreakdown breakdown = new MoneyBreakdown(new BigDecimal("410000"),
                new BigDecimal("56000"), new BigDecimal("15000"), new BigDecimal("41000"),
                new BigDecimal("91390"), new BigDecimal("613390"));
        Order pending = crearPedido();
        assertThrows(DomainException.class,
                () -> pending.registerActualWeight(new BigDecimal("2.0"), breakdown, Instant.now()));

        Order bought = pending.changeStatus(OrderStatus.COMPRADO, "Pagado", Instant.now());
        assertThrows(DomainException.class,
                () -> bought.registerActualWeight(null, breakdown, Instant.now()));
        assertThrows(DomainException.class,
                () -> bought.registerActualWeight(BigDecimal.ZERO, breakdown, Instant.now()));

        Order inTransit = bought
                .changeStatus(OrderStatus.EN_BODEGA, "Bodega", Instant.now())
                .changeStatus(OrderStatus.EN_TRANSITO, "Tránsito", Instant.now());
        assertThrows(DomainException.class,
                () -> inTransit.registerActualWeight(new BigDecimal("2.5"), breakdown, Instant.now()));
    }

    @Test
    void cotizacionRespetaVigenciaDe24HorasYEnumsExponenEtiquetas() {
        Instant now = Instant.parse("2026-12-09T12:00:00Z");
        StoreOffer offer = new StoreOffer("Amazon US", "Mouse", "https://amazon.com/dp/M1",
                null, new BigDecimal("20.00"), new BigDecimal("0.5"));
        MoneyBreakdown breakdown = new MoneyBreakdown(new BigDecimal("82000"),
                new BigDecimal("14000"), new BigDecimal("15000"), new BigDecimal("8200"),
                new BigDecimal("21090"), new BigDecimal("140290"));
        Quotation quotation = Quotation.create(1L, offer, new BigDecimal("4100"), 1L, breakdown,
                now, now.plusSeconds(86_400));

        assertFalse(quotation.isExpired(now.plusSeconds(3600)));
        assertTrue(quotation.isExpired(now.plusSeconds(86_401)));

        for (PaymentMethod method : PaymentMethod.values()) {
            assertFalse(method.label().isBlank());
        }
        for (QuotationStatus status : QuotationStatus.values()) {
            assertFalse(status.label().isBlank());
        }
        for (PreAlertStatus status : PreAlertStatus.values()) {
            assertFalse(status.label().isBlank());
        }
        WarehouseRate rate = new WarehouseRate(1L, "Estándar", new BigDecimal("28000"),
                new BigDecimal("15000"), new BigDecimal("10"), new BigDecimal("19"), true);
        assertFalse(rate.toggled().active());
        assertEquals("ROLE_ADMIN", Role.ADMIN.authority());
        assertEquals("ROLE_USER", Role.USER.authority());
        User admin = User.registered("Admin", "a@t.co", "h", Role.ADMIN, null, null);
        assertTrue(admin.isAdmin());
    }

    private Order crearPedido() {
        return new Order(1L, "TC-20261116-0001", 1L, "cliente@tuencargo.com", 1L, "Producto",
                "Amazon US", new BigDecimal("500000"), OrderStatus.PENDIENTE_PAGO, Instant.now(),
                Instant.now(), new ArrayList<>());
    }
}
