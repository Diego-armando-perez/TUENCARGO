package com.tuencargo.infrastructure.adapter;

import com.tuencargo.application.ports.out.PaymentGatewayPort;
import com.tuencargo.domain.model.PaymentMethod;
import com.tuencargo.domain.model.StoreOffer;
import com.tuencargo.infrastructure.adapter.email.MockEmailAdapter;
import com.tuencargo.infrastructure.adapter.fx.MockExchangeRateAdapter;
import com.tuencargo.infrastructure.adapter.payment.MockPsePaymentAdapter;
import com.tuencargo.infrastructure.adapter.security.BCryptPasswordHasherAdapter;
import com.tuencargo.infrastructure.adapter.store.MockStoreCatalogAdapter;
import com.tuencargo.infrastructure.web.Formats;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MockAdaptersTest {

    @Test
    void catalogoSimuladoGeneraOfertasDeterministasYFormateaTitulos() {
        MockStoreCatalogAdapter adapter = new MockStoreCatalogAdapter();

        assertTrue(adapter.findOffers(null).isEmpty());
        assertTrue(adapter.findOffers("   ").isEmpty());

        List<StoreOffer> offers = adapter.findOffers(
                "https://www.amazon.com/dp/sony-wh_1000xm5.html?ref=123#top");
        assertEquals(3, offers.size());
        assertEquals("Amazon US", offers.get(0).store());
        assertEquals("Sony Wh 1000xm5", offers.get(0).productName());
        assertEquals(offers, adapter.findOffers(
                "https://www.amazon.com/dp/sony-wh_1000xm5.html?ref=123#top"));

        List<StoreOffer> fallbackTitle = adapter.findOffers("https://www.amazon.com/");
        assertEquals("Producto importado desde link", fallbackTitle.get(0).productName());

        String longSlug = "a".repeat(140);
        List<StoreOffer> truncated = adapter.findOffers("https://www.amazon.com/" + longSlug);
        assertEquals(120, truncated.get(0).productName().length());
    }

    @Test
    void pasarelaPseSimuladaApruebaRechazaYReembolsa() {
        MockPsePaymentAdapter adapter = new MockPsePaymentAdapter();

        PaymentGatewayPort.PaymentResult approved = adapter.charge(
                new PaymentGatewayPort.PaymentRequest("TC-1", new BigDecimal("500000"),
                        PaymentMethod.PSE, "1020304050"));
        assertTrue(approved.approved());
        assertTrue(approved.reference().startsWith("PSE-"));

        PaymentGatewayPort.PaymentResult rejected = adapter.charge(
                new PaymentGatewayPort.PaymentRequest("TC-2", new BigDecimal("500000"),
                        PaymentMethod.PSE, "1020304059"));
        assertFalse(rejected.approved());

        PaymentGatewayPort.PaymentResult nullDoc = adapter.charge(
                new PaymentGatewayPort.PaymentRequest("TC-3", new BigDecimal("500000"),
                        PaymentMethod.CARD, null));
        assertTrue(nullDoc.approved());

        PaymentGatewayPort.RefundResult refund = adapter.refund(
                new PaymentGatewayPort.RefundRequest("TC-1", new BigDecimal("500000")));
        assertTrue(refund.approved());
        assertTrue(refund.reference().startsWith("REV-"));
    }

    @Test
    void correoTrmHasherYFormatosBasicos() {
        new MockEmailAdapter().send("a@b.co", "Asunto", "Cuerpo");
        assertEquals(new BigDecimal("4100.00"),
                new MockExchangeRateAdapter(new BigDecimal("4100.00")).usdToCop());

        BCryptPasswordHasherAdapter hasher = new BCryptPasswordHasherAdapter(new BCryptPasswordEncoder());
        String hash = hasher.hash("ClaveSegura123*");
        assertNotEquals("ClaveSegura123*", hash);
        assertTrue(hasher.matches("ClaveSegura123*", hash));
        assertFalse(hasher.matches("otra", hash));

        Formats formats = new Formats();
        assertEquals("0", formats.money(null));
        assertFalse(formats.money(new BigDecimal("613390")).isBlank());
        assertEquals("", formats.dt(null));
        assertEquals("09/12/2026 10:30", formats.dt(Instant.parse("2026-12-09T15:30:00Z")));
        assertEquals("", formats.date((Instant) null));
        assertEquals("09/12/2026", formats.date(Instant.parse("2026-12-09T15:30:00Z")));
        assertEquals("", formats.date((LocalDate) null));
        assertEquals("11/12/2026", formats.date(LocalDate.of(2026, 12, 11)));
    }
}
