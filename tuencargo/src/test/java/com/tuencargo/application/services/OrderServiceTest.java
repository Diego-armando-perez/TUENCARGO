package com.tuencargo.application.services;

import com.tuencargo.application.ports.in.NotificationUseCase;
import com.tuencargo.application.ports.out.OrderNumberPort;
import com.tuencargo.application.ports.out.OrderRepositoryPort;
import com.tuencargo.application.ports.out.PaymentGatewayPort;
import com.tuencargo.application.ports.out.QuotationRepositoryPort;
import com.tuencargo.application.ports.out.UserRepositoryPort;
import com.tuencargo.application.ports.out.WarehouseRateRepositoryPort;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.domain.exception.QuotationExpiredException;
import com.tuencargo.domain.model.MoneyBreakdown;
import com.tuencargo.domain.model.Order;
import com.tuencargo.domain.model.OrderEvent;
import com.tuencargo.domain.model.OrderStatus;
import com.tuencargo.domain.model.Quotation;
import com.tuencargo.domain.model.QuotationStatus;
import com.tuencargo.domain.model.Role;
import com.tuencargo.domain.model.User;
import com.tuencargo.domain.model.WarehouseRate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T15:30:00Z");
    private static final Long USER_ID = 1L;
    private static final Long QUOTATION_ID = 9L;

    private OrderRepositoryPort orders;
    private QuotationRepositoryPort quotations;
    private OrderNumberPort orderNumbers;
    private WarehouseRateRepositoryPort rates;
    private UserRepositoryPort users;
    private NotificationUseCase notifications;
    private PaymentGatewayPort payments;
    private OrderService service;

    @BeforeEach
    void setUp() {
        orders = mock(OrderRepositoryPort.class);
        quotations = mock(QuotationRepositoryPort.class);
        orderNumbers = mock(OrderNumberPort.class);
        rates = mock(WarehouseRateRepositoryPort.class);
        users = mock(UserRepositoryPort.class);
        notifications = mock(NotificationUseCase.class);
        payments = mock(PaymentGatewayPort.class);
        service = new OrderService(orders, quotations, orderNumbers, rates, users, notifications,
                payments, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void marcaLaCotizacionVencidaYNoCreaPedido() {
        Quotation expired = quotation(QuotationStatus.VIGENTE, NOW.minusSeconds(60));
        when(quotations.findById(QUOTATION_ID)).thenReturn(Optional.of(expired));
        when(orders.existsByQuotationId(QUOTATION_ID)).thenReturn(false);

        assertThrows(QuotationExpiredException.class,
                () -> service.createFromQuotation(QUOTATION_ID, USER_ID));

        verify(quotations).save(argThat(q -> q.status() == QuotationStatus.VENCIDA));
        verify(orders, never()).save(any());
    }

    @Test
    void unaCotizacionConsumidaNoSeMarcaVencida() {
        Quotation consumed = quotation(QuotationStatus.CONSUMIDA, NOW.plusSeconds(3600));
        when(quotations.findById(QUOTATION_ID)).thenReturn(Optional.of(consumed));
        when(orders.existsByQuotationId(QUOTATION_ID)).thenReturn(false);

        assertThrows(DomainException.class,
                () -> service.createFromQuotation(QUOTATION_ID, USER_ID));

        verify(quotations, never()).save(any());
        verify(orders, never()).save(any());
    }

    @Test
    void noPermiteDosPedidosParaLaMismaCotizacion() {
        Quotation quotation = quotation(QuotationStatus.VIGENTE, NOW.plusSeconds(3600));
        when(quotations.findById(QUOTATION_ID)).thenReturn(Optional.of(quotation));
        when(orders.existsByQuotationId(QUOTATION_ID)).thenReturn(true);

        assertThrows(DomainException.class,
                () -> service.createFromQuotation(QUOTATION_ID, USER_ID));

        verify(orders, never()).save(any());
    }

    @Test
    void creaElPedidoConElConsecutivoDiarioYConsumeLaCotizacion() {
        Quotation quotation = quotation(QuotationStatus.VIGENTE, NOW.plusSeconds(3600));
        when(quotations.findById(QUOTATION_ID)).thenReturn(Optional.of(quotation));
        when(orders.existsByQuotationId(QUOTATION_ID)).thenReturn(false);
        when(users.findById(USER_ID)).thenReturn(Optional.of(
                User.registered("Cliente Demo", "cliente@tuencargo.com", "hash", Role.USER,
                        null, NOW)));
        when(orderNumbers.next(NOW)).thenReturn("TC-20261209-0007");
        when(orders.save(any())).thenAnswer(invocation ->
                ((Order) invocation.getArgument(0)).withId(5L));

        Order created = service.createFromQuotation(QUOTATION_ID, USER_ID);

        assertEquals("TC-20261209-0007", created.orderNumber());
        assertEquals(5L, created.id());
        verify(quotations).save(argThat(q -> q.status() == QuotationStatus.CONSUMIDA));
        verify(notifications).notifyUser(any(), any(), any(), any(), any());
    }

    @Test
    void registraElPesoRealYRecalculaElTotal() {
        Order order = order(OrderStatus.COMPRADO, null);
        Quotation quotation = quotation(QuotationStatus.CONSUMIDA, NOW.plusSeconds(3600));
        WarehouseRate rate = new WarehouseRate(1L, "Estándar", new BigDecimal("28000"),
                new BigDecimal("15000"), new BigDecimal("10"), new BigDecimal("19"), true);
        when(orders.findById(5L)).thenReturn(Optional.of(order));
        when(quotations.findById(QUOTATION_ID)).thenReturn(Optional.of(quotation));
        when(rates.findById(1L)).thenReturn(Optional.of(rate));
        when(orders.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Order updated = service.registerActualWeight(5L, new BigDecimal("3.0"));

        assertEquals(new BigDecimal("3.000"), updated.actualWeightLb());
        assertEquals(new BigDecimal("646710"), updated.totalCop());
        verify(notifications).notifyUser(any(), any(), any(), any(), any());
    }

    @Test
    void rechazaUnPesoRealNoPositivo() {
        when(orders.findById(5L)).thenReturn(Optional.of(order(OrderStatus.COMPRADO, null)));

        assertThrows(DomainException.class,
                () -> service.registerActualWeight(5L, BigDecimal.ZERO));

        verify(orders, never()).save(any());
    }

    @Test
    void noPermiteRecibirEnBodegaSinPesoReal() {
        when(orders.findById(5L)).thenReturn(Optional.of(order(OrderStatus.COMPRADO, null)));

        assertThrows(DomainException.class, () -> service.advanceLogisticStatus(5L, "Llegó"));

        verify(orders, never()).save(any());
    }

    @Test
    void cancelarUnPedidoCompradoSolicitaElReembolso() {
        when(orders.findById(5L)).thenReturn(Optional.of(order(OrderStatus.COMPRADO, null)));
        when(payments.refund(any())).thenReturn(
                new PaymentGatewayPort.RefundResult(true, "REV-1", "Aprobado"));
        when(orders.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Order cancelled = service.cancel(5L, USER_ID);

        assertEquals(OrderStatus.CANCELADO, cancelled.status());
        verify(payments).refund(argThat(request ->
                request.amountCop().compareTo(new BigDecimal("613390")) == 0));
        verify(notifications).notifyUser(any(), any(), any(), any(), any());
    }

    @Test
    void siElReembolsoFallaElPedidoSigueComprado() {
        when(orders.findById(5L)).thenReturn(Optional.of(order(OrderStatus.COMPRADO, null)));
        when(payments.refund(any())).thenReturn(
                new PaymentGatewayPort.RefundResult(false, "REV-2", "Cuenta bloqueada"));

        assertThrows(DomainException.class, () -> service.cancel(5L, USER_ID));

        verify(orders, never()).save(any());
    }

    @Test
    void cancelarUnPedidoSinPagarNoSolicitaReembolso() {
        when(orders.findById(5L)).thenReturn(Optional.of(order(OrderStatus.PENDIENTE_PAGO, null)));
        when(orders.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Order cancelled = service.cancel(5L, USER_ID);

        assertEquals(OrderStatus.CANCELADO, cancelled.status());
        verify(payments, never()).refund(any());
    }

    @Test
    void avanzaTodoElCicloLogisticoCuandoTienePesoRealYRechazaEstadosFinales() {
        Order boughtWithWeight = order(OrderStatus.COMPRADO, new BigDecimal("2.500"));
        when(orders.findById(5L)).thenReturn(Optional.of(boughtWithWeight));
        when(orders.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Order inWarehouse = service.advanceLogisticStatus(5L, "   ");
        assertEquals(OrderStatus.EN_BODEGA, inWarehouse.status());

        when(orders.findById(5L)).thenReturn(Optional.of(inWarehouse));
        Order inTransit = service.advanceLogisticStatus(5L, "Despachado");
        assertEquals(OrderStatus.EN_TRANSITO, inTransit.status());

        when(orders.findById(5L)).thenReturn(Optional.of(inTransit));
        Order inCustoms = service.advanceLogisticStatus(5L, "Aduana");
        assertEquals(OrderStatus.EN_ADUANA, inCustoms.status());

        when(orders.findById(5L)).thenReturn(Optional.of(inCustoms));
        Order delivered = service.advanceLogisticStatus(5L, "Entregado");
        assertEquals(OrderStatus.ENTREGADO, delivered.status());

        when(orders.findById(5L)).thenReturn(Optional.of(delivered));
        assertThrows(DomainException.class, () -> service.advanceLogisticStatus(5L, "Extra"));
    }

    @Test
    void validaPertenenciaYConsultasDePedidos() {
        when(quotations.findById(99L)).thenReturn(Optional.empty());
        assertThrows(com.tuencargo.domain.exception.NotFoundException.class,
                () -> service.createFromQuotation(99L, USER_ID));

        Quotation ofOther = quotation(QuotationStatus.VIGENTE, NOW.plusSeconds(3600));
        when(quotations.findById(QUOTATION_ID)).thenReturn(Optional.of(ofOther));
        assertThrows(com.tuencargo.domain.exception.NotFoundException.class,
                () -> service.createFromQuotation(QUOTATION_ID, 999L));

        when(orders.findById(5L)).thenReturn(Optional.of(order(OrderStatus.PENDIENTE_PAGO, null)));
        assertThrows(com.tuencargo.domain.exception.NotFoundException.class,
                () -> service.cancel(5L, 999L));

        when(orders.findById(88L)).thenReturn(Optional.empty());
        assertThrows(com.tuencargo.domain.exception.NotFoundException.class, () -> service.get(88L));

        when(orders.findByUserId(USER_ID)).thenReturn(List.of(order(OrderStatus.COMPRADO, null)));
        when(orders.findAll()).thenReturn(List.of(order(OrderStatus.COMPRADO, null)));
        assertEquals(1, service.listByUser(USER_ID).size());
        assertEquals(1, service.listAll().size());
    }

    @Test
    void lasOperacionesDeEscrituraSonTransaccionales() throws Exception {
        Transactional create = OrderService.class
                .getMethod("createFromQuotation", Long.class, Long.class)
                .getAnnotation(Transactional.class);
        assertNotNull(create);
        assertArrayEquals(new Class<?>[]{QuotationExpiredException.class}, create.noRollbackFor());

        assertNotNull(OrderService.class
                .getMethod("advanceLogisticStatus", Long.class, String.class)
                .getAnnotation(Transactional.class));
        assertNotNull(OrderService.class
                .getMethod("registerActualWeight", Long.class, BigDecimal.class)
                .getAnnotation(Transactional.class));
        assertNotNull(OrderService.class
                .getMethod("cancel", Long.class, Long.class)
                .getAnnotation(Transactional.class));
    }

    private Order order(OrderStatus status, BigDecimal actualWeight) {
        return new Order(5L, "TC-20261209-0009", USER_ID, "cliente@tuencargo.com", QUOTATION_ID,
                "Audífonos", "Amazon US", new BigDecimal("613390"), status, NOW, NOW,
                new BigDecimal("2.0"), actualWeight,
                List.of(new OrderEvent(OrderStatus.PENDIENTE_PAGO, NOW, "Pedido creado")));
    }

    private Quotation quotation(QuotationStatus status, Instant expiresAt) {
        MoneyBreakdown breakdown = new MoneyBreakdown(new BigDecimal("410000"),
                new BigDecimal("56000"), new BigDecimal("15000"), new BigDecimal("41000"),
                new BigDecimal("91390"), new BigDecimal("613390"));
        return new Quotation(QUOTATION_ID, USER_ID, "https://amazon.com/dp/X", "Amazon US",
                "Audífonos", null, new BigDecimal("100.00"), new BigDecimal("2.0"),
                new BigDecimal("4100"), 1L, breakdown, NOW.minusSeconds(3600), expiresAt, status);
    }
}
