package com.tuencargo.application.services;

import com.tuencargo.application.ports.in.NotificationUseCase;
import com.tuencargo.application.ports.in.PaymentUseCase.PaymentOutcome;
import com.tuencargo.application.ports.out.OrderRepositoryPort;
import com.tuencargo.application.ports.out.PaymentGatewayPort;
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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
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
    void unPagoRechazadoNoCambiaElEstadoDelPedido() {
        Order order = new Order(1L, "TC-20261209-0001", 1L, "cliente@tuencargo.com", 9L,
                "Audífonos", "Amazon US", new BigDecimal("613390"),
                OrderStatus.PENDIENTE_PAGO, NOW, NOW, new ArrayList<>());
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        when(gateway.charge(any())).thenReturn(
                new PaymentGatewayPort.PaymentResult(false, "REF-9", "Fondos insuficientes"));

        PaymentOutcome outcome = service.pay(1L, 1L, PaymentMethod.PSE, "1020304050");

        assertFalse(outcome.approved());
        verify(orders, never()).save(any());
    }
}
