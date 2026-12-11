package com.tuencargo.application.services;

import com.tuencargo.application.ports.in.NotificationUseCase;
import com.tuencargo.application.ports.in.PaymentUseCase.PaymentOutcome;
import com.tuencargo.application.ports.out.OrderRepositoryPort;
import com.tuencargo.application.ports.out.PaymentGatewayPort;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.domain.exception.NotFoundException;
import com.tuencargo.domain.model.Order;
import com.tuencargo.domain.model.OrderStatus;
import com.tuencargo.domain.model.PaymentMethod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T15:30:00Z");

    private OrderRepositoryPort orders;
    private PaymentGatewayPort gateway;
    private NotificationUseCase notifications;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        orders = mock(OrderRepositoryPort.class);
        gateway = mock(PaymentGatewayPort.class);
        notifications = mock(NotificationUseCase.class);
        service = new PaymentService(orders, gateway, notifications,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void elPagoEsTransaccional() throws Exception {
        assertNotNull(PaymentService.class
                .getMethod("pay", Long.class, Long.class, PaymentMethod.class, String.class)
                .getAnnotation(Transactional.class));
    }

    @Test
    void unPagoAprobadoCambiaElPedidoACompradoYNotifica() {
        Order order = pendingOrder(1L, 1L);
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        when(gateway.charge(any())).thenReturn(
                new PaymentGatewayPort.PaymentResult(true, "PSE-12345678", "Pago aprobado"));
        when(orders.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PaymentOutcome outcome = service.pay(1L, 1L, null, "1020304050");

        assertTrue(outcome.approved());
        assertEquals("PSE-12345678", outcome.reference());
        verify(orders).save(argThat(saved -> saved.status() == OrderStatus.COMPRADO));
        verify(notifications).notifyUser(eq(1L), eq("cliente@tuencargo.com"), any(), any(), eq("PAGO"));
    }

    @Test
    void unPagoRechazadoNoCambiaElEstadoDelPedido() {
        Order order = pendingOrder(1L, 1L);
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        when(gateway.charge(any())).thenReturn(
                new PaymentGatewayPort.PaymentResult(false, "REF-9", "Fondos insuficientes"));

        PaymentOutcome outcome = service.pay(1L, 1L, PaymentMethod.PSE, "1020304050");

        assertFalse(outcome.approved());
        verify(orders, never()).save(any());
        verify(notifications).notifyUser(eq(1L), eq("cliente@tuencargo.com"), any(), any(), eq("PAGO"));
    }

    @Test
    void validaExistenciaPertenenciaEstadoYDocumentoAntesDeCobrar() {
        when(orders.findById(99L)).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class,
                () -> service.pay(99L, 1L, PaymentMethod.PSE, "1020304050"));

        when(orders.findById(1L)).thenReturn(Optional.of(pendingOrder(1L, 2L)));
        assertThrows(NotFoundException.class,
                () -> service.pay(1L, 1L, PaymentMethod.PSE, "1020304050"));

        Order alreadyBought = new Order(2L, "TC-20261209-0002", 1L, "cliente@tuencargo.com", 9L,
                "Audífonos", "Amazon US", new BigDecimal("613390"),
                OrderStatus.COMPRADO, NOW, NOW, new ArrayList<>());
        when(orders.findById(2L)).thenReturn(Optional.of(alreadyBought));
        assertThrows(DomainException.class,
                () -> service.pay(2L, 1L, PaymentMethod.PSE, "1020304050"));

        when(orders.findById(3L)).thenReturn(Optional.of(pendingOrder(3L, 1L)));
        assertThrows(DomainException.class, () -> service.pay(3L, 1L, PaymentMethod.PSE, "12345"));
        assertThrows(DomainException.class, () -> service.pay(3L, 1L, PaymentMethod.PSE, null));
        verify(gateway, never()).charge(any());
    }

    private static Order pendingOrder(Long id, Long userId) {
        return new Order(id, "TC-20261209-0001", userId, "cliente@tuencargo.com", 9L,
                "Audífonos", "Amazon US", new BigDecimal("613390"),
                OrderStatus.PENDIENTE_PAGO, NOW, NOW, new ArrayList<>());
    }
}
