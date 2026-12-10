package com.tuencargo.application.services;

import com.tuencargo.application.ports.in.NotificationUseCase;
import com.tuencargo.application.ports.in.OrderUseCase;
import com.tuencargo.application.ports.out.OrderNumberPort;
import com.tuencargo.application.ports.out.OrderRepositoryPort;
import com.tuencargo.application.ports.out.PaymentGatewayPort;
import com.tuencargo.application.ports.out.QuotationRepositoryPort;
import com.tuencargo.application.ports.out.UserRepositoryPort;
import com.tuencargo.application.ports.out.WarehouseRateRepositoryPort;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.domain.exception.NotFoundException;
import com.tuencargo.domain.exception.QuotationExpiredException;
import com.tuencargo.domain.model.MoneyBreakdown;
import com.tuencargo.domain.model.Order;
import com.tuencargo.domain.model.OrderStatus;
import com.tuencargo.domain.model.Quotation;
import com.tuencargo.domain.model.QuotationStatus;
import com.tuencargo.domain.model.StoreOffer;
import com.tuencargo.domain.model.User;
import com.tuencargo.domain.model.WarehouseRate;
import com.tuencargo.domain.service.QuotationCalculator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Servicio de aplicación: crea pedidos desde cotizaciones vigentes y gestiona
 * el avance logístico aplicando la máquina de estados del dominio.
 */
@Service
public class OrderService implements OrderUseCase {

    private final OrderRepositoryPort orders;
    private final QuotationRepositoryPort quotations;
    private final OrderNumberPort orderNumbers;
    private final WarehouseRateRepositoryPort rates;
    private final UserRepositoryPort users;
    private final NotificationUseCase notifications;
    private final PaymentGatewayPort payments;
    private final Clock clock;

    public OrderService(OrderRepositoryPort orders, QuotationRepositoryPort quotations,
                        OrderNumberPort orderNumbers, WarehouseRateRepositoryPort rates,
                        UserRepositoryPort users, NotificationUseCase notifications,
                        PaymentGatewayPort payments, Clock clock) {
        this.orders = orders;
        this.quotations = quotations;
        this.orderNumbers = orderNumbers;
        this.rates = rates;
        this.users = users;
        this.notifications = notifications;
        this.payments = payments;
        this.clock = clock;
    }

    @Override
    @Transactional(noRollbackFor = QuotationExpiredException.class)
    public Order createFromQuotation(Long quotationId, Long userId) {
        Quotation quotation = quotations.findById(quotationId)
                .orElseThrow(() -> new NotFoundException("La cotización no existe"));
        if (!quotation.userId().equals(userId)) {
            throw new NotFoundException("La cotización no existe para este usuario");
        }
        if (orders.existsByQuotationId(quotationId)) {
            throw new DomainException("La cotización ya tiene un pedido asociado");
        }
        if (quotation.status() == QuotationStatus.CONSUMIDA) {
            throw new DomainException("La cotización ya fue usada en otro pedido");
        }
        Instant now = clock.instant();
        if (quotation.status() == QuotationStatus.VENCIDA || quotation.isExpired(now)) {
            if (quotation.status() == QuotationStatus.VIGENTE) {
                quotations.save(quotation.withStatus(QuotationStatus.VENCIDA));
            }
            throw new QuotationExpiredException("La cotización venció. Genera una nueva.");
        }
        User user = users.findById(userId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        String orderNumber = orderNumbers.next(now);
        Order order = Order.fromQuotation(quotation, userId, user.email(), orderNumber, now);
        Order saved = orders.save(order);
        quotations.save(quotation.withStatus(QuotationStatus.CONSUMIDA));
        notifications.notifyUser(userId, user.email(), "Pedido " + orderNumber + " creado",
                "Creamos tu pedido para '" + quotation.productName() + "' por un total de $"
                        + quotation.breakdown().totalCop() + " COP. Completa el pago para continuar.",
                "PEDIDO");
        return saved;
    }

    @Override
    public Order get(Long orderId) {
        return orders.findById(orderId)
                .orElseThrow(() -> new NotFoundException("El pedido no existe"));
    }

    @Override
    public List<Order> listByUser(Long userId) {
        return orders.findByUserId(userId);
    }

    @Override
    public List<Order> listAll() {
        return orders.findAll();
    }

    @Override
    @Transactional
    public Order advanceLogisticStatus(Long orderId, String note) {
        Order order = get(orderId);
        OrderStatus next = order.status().nextLogisticStatus();
        if (next == null) {
            throw new DomainException("El pedido en estado '" + order.status().label()
                    + "' no puede avanzar de etapa");
        }
        if (next == OrderStatus.EN_BODEGA && order.actualWeightLb() == null) {
            throw new DomainException("Registra el peso real del paquete antes de recibirlo en bodega");
        }
        String detail = note == null || note.isBlank()
                ? "Actualizado por el administrador de bodega" : note.trim();
        Order updated = orders.save(order.changeStatus(next, detail, clock.instant()));
        notifyCustomer(updated, "Actualización de tu pedido " + updated.orderNumber(),
                "Tu pedido paso a: " + next.label() + ". " + detail);
        return updated;
    }

    @Override
    @Transactional
    public Order registerActualWeight(Long orderId, BigDecimal weightLb) {
        Order order = get(orderId);
        if (weightLb == null || weightLb.signum() <= 0) {
            throw new DomainException("El peso real debe ser mayor que cero");
        }
        Quotation quotation = quotations.findById(order.quotationId())
                .orElseThrow(() -> new NotFoundException("La cotización del pedido no existe"));
        WarehouseRate rate = rates.findById(quotation.rateId())
                .orElseThrow(() -> new DomainException(
                        "La tarifa original de la cotización ya no está disponible"));
        StoreOffer offer = new StoreOffer(quotation.store(), quotation.productName(),
                quotation.productUrl(), quotation.imageUrl(), quotation.priceUsd(), weightLb);
        MoneyBreakdown breakdown = QuotationCalculator.calculate(offer, rate, quotation.trm());
        Order updated = orders.save(order.registerActualWeight(weightLb, breakdown,
                clock.instant()));
        notifyCustomer(updated, "Peso real de tu pedido " + updated.orderNumber(),
                "Pesamos tu paquete en bodega: " + updated.actualWeightLb().toPlainString()
                        + " lb. El nuevo total es $" + updated.totalCop() + " COP.");
        return updated;
    }

    @Override
    @Transactional
    public Order cancel(Long orderId, Long userId) {
        Order order = get(orderId);
        if (!order.userId().equals(userId)) {
            throw new NotFoundException("El pedido no existe");
        }
        String note = "Cancelado por el cliente";
        String body = "Cancelamos tu pedido. Si fue un error, puedes generar una nueva cotización.";
        if (order.status() == OrderStatus.COMPRADO) {
            PaymentGatewayPort.RefundResult refund = payments.refund(
                    new PaymentGatewayPort.RefundRequest(order.orderNumber(), order.totalCop()));
            if (!refund.approved()) {
                throw new DomainException("No pudimos procesar el reembolso: " + refund.message());
            }
            note = "Cancelado por el cliente. Reembolso aprobado (ref. " + refund.reference() + ")";
            body = "Cancelamos tu pedido y aprobamos el reembolso de $" + order.totalCop()
                    + " COP. Referencia: " + refund.reference() + ".";
        }
        Order updated = orders.save(order.changeStatus(OrderStatus.CANCELADO, note, clock.instant()));
        notifyCustomer(updated, "Pedido " + updated.orderNumber() + " cancelado", body);
        return updated;
    }

    private void notifyCustomer(Order order, String subject, String body) {
        notifications.notifyUser(order.userId(), order.customerEmail(), subject, body, "PEDIDO");
    }
}
