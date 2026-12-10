package com.tuencargo.application.services;

import com.tuencargo.application.ports.out.QuotationRepositoryPort;
import com.tuencargo.application.ports.out.UserRepositoryPort;
import com.tuencargo.domain.exception.QuotationExpiredException;
import com.tuencargo.domain.model.MoneyBreakdown;
import com.tuencargo.domain.model.Quotation;
import com.tuencargo.domain.model.QuotationStatus;
import com.tuencargo.domain.model.Role;
import com.tuencargo.domain.model.StoreOffer;
import com.tuencargo.domain.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:tuencargo-hardening;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
class OrderServiceIntegrationTest {

    @Autowired
    private OrderService orders;

    @Autowired
    private QuotationRepositoryPort quotations;

    @Autowired
    private UserRepositoryPort users;

    @Test
    void laCotizacionVencidaQuedaMarcadaAunqueLaOperacionFalle() {
        User user = users.save(User.registered("Prueba Vencida",
                "vencida-" + UUID.randomUUID() + "@tuencargo.test", "hash", Role.USER, null,
                Instant.now()));
        Instant created = Instant.now().minus(Duration.ofHours(25));
        StoreOffer offer = new StoreOffer("Amazon US", "Audífonos", "https://amazon.com/dp/X",
                null, new BigDecimal("100.00"), new BigDecimal("2.0"));
        MoneyBreakdown breakdown = new MoneyBreakdown(new BigDecimal("410000"),
                new BigDecimal("56000"), new BigDecimal("15000"), new BigDecimal("41000"),
                new BigDecimal("91390"), new BigDecimal("613390"));
        Quotation quotation = quotations.save(Quotation.create(user.id(), offer,
                new BigDecimal("4100"), 1L, breakdown, created,
                created.plus(Duration.ofHours(24))));

        assertThrows(QuotationExpiredException.class,
                () -> orders.createFromQuotation(quotation.id(), user.id()));

        assertEquals(QuotationStatus.VENCIDA,
                quotations.findById(quotation.id()).orElseThrow().status());
    }
}
