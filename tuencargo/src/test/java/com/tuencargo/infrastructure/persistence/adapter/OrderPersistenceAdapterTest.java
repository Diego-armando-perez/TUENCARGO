package com.tuencargo.infrastructure.persistence.adapter;

import com.tuencargo.application.ports.out.OrderRepositoryPort;
import com.tuencargo.application.ports.out.QuotationRepositoryPort;
import com.tuencargo.application.ports.out.UserRepositoryPort;
import com.tuencargo.application.ports.out.WarehouseRateRepositoryPort;
import com.tuencargo.domain.model.MoneyBreakdown;
import com.tuencargo.domain.model.Order;
import com.tuencargo.domain.model.OrderStatus;
import com.tuencargo.domain.model.Quotation;
import com.tuencargo.domain.model.Role;
import com.tuencargo.domain.model.StoreOffer;
import com.tuencargo.domain.model.User;
import com.tuencargo.domain.model.WarehouseRate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:order-adapter;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
@Transactional
class OrderPersistenceAdapterTest {

    @Autowired
    private OrderRepositoryPort orders;

    @Autowired
    private QuotationRepositoryPort quotations;

    @Autowired
    private WarehouseRateRepositoryPort rates;

    @Autowired
    private UserRepositoryPort users;

    @Test
    void guardaYRecuperaPesosEventosYConsultas() {
        Instant now = Instant.now();
        String email = "adapter-" + UUID.randomUUID() + "@tuencargo.test";
        User user = users.save(User.registered("Cliente Adapter", email, "hash", Role.USER,
                null, now));
        WarehouseRate rate = rates.save(new WarehouseRate(null, "Estándar",
                new BigDecimal("28000"), new BigDecimal("15000"), new BigDecimal("10"),
                new BigDecimal("19"), true));
        MoneyBreakdown breakdown = new MoneyBreakdown(new BigDecimal("410000"),
                new BigDecimal("56000"), new BigDecimal("15000"), new BigDecimal("41000"),
                new BigDecimal("91390"), new BigDecimal("613390"));
        StoreOffer offer = new StoreOffer("Amazon US", "Audífonos", "https://amazon.com/dp/X",
                null, new BigDecimal("100.00"), new BigDecimal("2.0"));
        Quotation quotation = quotations.save(Quotation.create(user.id(), offer,
                new BigDecimal("4100"), rate.id(), breakdown, now, now.plusSeconds(86_400)));

        Order saved = orders.save(Order.fromQuotation(quotation, user.id(), email,
                "TC-20261209-0099", now));

        assertTrue(saved.id() != null);
        assertTrue(orders.existsByQuotationId(quotation.id()));
        assertEquals(1, orders.findByUserId(user.id()).size());
        assertTrue(orders.findAll().stream().anyMatch(order -> order.id().equals(saved.id())));
        assertEquals(new BigDecimal("2.0"), saved.estimatedWeightLb());
        assertNull(saved.actualWeightLb());

        Order bought = orders.save(saved.changeStatus(OrderStatus.COMPRADO,
                "Pago aprobado en la prueba", now.plusSeconds(30)));
        Order weighed = orders.save(bought.registerActualWeight(new BigDecimal("3.0"),
                new MoneyBreakdown(new BigDecimal("410000"), new BigDecimal("84000"),
                        new BigDecimal("15000"), new BigDecimal("41000"), new BigDecimal("91390"),
                        new BigDecimal("641390")), now.plusSeconds(60)));

        assertEquals(OrderStatus.COMPRADO, weighed.status());
        assertEquals(new BigDecimal("3.000"), weighed.actualWeightLb());
        assertEquals(new BigDecimal("641390"), weighed.totalCop());
        assertEquals(3, weighed.events().size());

        Order advanced = orders.save(weighed.changeStatus(OrderStatus.CANCELADO,
                "Prueba de persistencia", now.plusSeconds(120)));

        assertEquals(OrderStatus.CANCELADO, advanced.status());
        assertEquals(4, orders.findById(saved.id()).orElseThrow().events().size());
        assertEquals(4, orders.save(advanced).events().size());
    }

    @Test
    void guardaYBuscaLaVerificacionDeCuenta() {
        Instant now = Instant.now();
        String email = "verifica-" + UUID.randomUUID() + "@tuencargo.test";
        String tokenHash = UUID.randomUUID().toString().replace("-", "")
                + UUID.randomUUID().toString().replace("-", "");
        User pending = users.save(User.pending("Cliente Pendiente", email, "hash", Role.USER,
                null, now, tokenHash, now.plusSeconds(86_400)));

        assertTrue(users.findByVerificationTokenHash(tokenHash).isPresent());
        assertTrue(users.findByEmail(email).isPresent());

        User verified = users.save(pending.markVerified());

        assertTrue(verified.emailVerified());
        assertNull(verified.verificationTokenHash());
        assertTrue(users.findByEmail(email).orElseThrow().emailVerified());
    }
}
