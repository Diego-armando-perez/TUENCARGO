package com.tuencargo.infrastructure.config;

import com.tuencargo.application.ports.out.EmailPort;
import com.tuencargo.application.ports.out.ExchangeRatePort;
import com.tuencargo.application.ports.out.PaymentGatewayPort;
import com.tuencargo.application.ports.out.StoreCatalogPort;
import com.tuencargo.infrastructure.adapter.email.MockEmailAdapter;
import com.tuencargo.infrastructure.adapter.fx.DatosAbiertosExchangeRateAdapter;
import com.tuencargo.infrastructure.adapter.fx.MockExchangeRateAdapter;
import com.tuencargo.infrastructure.adapter.payment.MockPsePaymentAdapter;
import com.tuencargo.infrastructure.adapter.store.JsoupStoreCatalogAdapter;
import com.tuencargo.infrastructure.adapter.store.MockStoreCatalogAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;

class IntegrationSelectionTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withPropertyValues("tuencargo.fx.usd-cop=4200.00")
            .withBean(Clock.class, Clock::systemUTC)
            .withBean(ObjectMapper.class, ObjectMapper::new)
            .withUserConfiguration(MockStoreCatalogAdapter.class, MockExchangeRateAdapter.class,
                    MockPsePaymentAdapter.class, MockEmailAdapter.class,
                    DatosAbiertosExchangeRateAdapter.class, JsoupStoreCatalogAdapter.class);

    @Test
    void porDefectoRegistraTodosLosAdaptadoresSimulados() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(StoreCatalogPort.class);
            assertThat(context).hasSingleBean(MockExchangeRateAdapter.class);
            assertThat(context).hasSingleBean(PaymentGatewayPort.class);
            assertThat(context).hasSingleBean(EmailPort.class);
        });
    }

    @Test
    void elModoDatosAbiertosUsaLaTrmRealYRetiraElSimulado() {
        runner.withPropertyValues("tuencargo.integrations.fx=datos-abiertos").run(context -> {
            assertThat(context).hasSingleBean(ExchangeRatePort.class);
            assertThat(context).hasSingleBean(DatosAbiertosExchangeRateAdapter.class);
            assertThat(context).doesNotHaveBean(MockExchangeRateAdapter.class);
        });
    }

    @Test
    void elModoScrapingUsaElAdaptadorJsoupYRetiraElSimulado() {
        runner.withPropertyValues("tuencargo.integrations.store=scraping").run(context -> {
            assertThat(context).hasSingleBean(StoreCatalogPort.class);
            assertThat(context).hasSingleBean(JsoupStoreCatalogAdapter.class);
            assertThat(context).doesNotHaveBean(MockStoreCatalogAdapter.class);
        });
    }

    @Test
    void unModoDistintoDeMockRetiraElAdaptadorSimulado() {
        runner.withPropertyValues("tuencargo.integrations.store=real").run(context ->
                assertThat(context).doesNotHaveBean(StoreCatalogPort.class));
        runner.withPropertyValues("tuencargo.integrations.payment=real").run(context ->
                assertThat(context).doesNotHaveBean(PaymentGatewayPort.class));
    }
}
