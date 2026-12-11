package com.tuencargo.infrastructure.config;

import com.tuencargo.application.ports.out.EmailPort;
import com.tuencargo.application.ports.out.ExchangeRatePort;
import com.tuencargo.application.ports.out.PaymentGatewayPort;
import com.tuencargo.application.ports.out.StoreCatalogPort;
import com.tuencargo.infrastructure.adapter.email.MockEmailAdapter;
import com.tuencargo.infrastructure.adapter.fx.MockExchangeRateAdapter;
import com.tuencargo.infrastructure.adapter.fx.SfcExchangeRateAdapter;
import com.tuencargo.infrastructure.adapter.payment.MockPsePaymentAdapter;
import com.tuencargo.infrastructure.adapter.store.MockStoreCatalogAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;

class IntegrationSelectionTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(Clock.class, Clock::systemUTC)
            .withPropertyValues("tuencargo.fx.usd-cop=4200.00")
            .withUserConfiguration(MockStoreCatalogAdapter.class, MockExchangeRateAdapter.class,
                    SfcExchangeRateAdapter.class, MockPsePaymentAdapter.class, MockEmailAdapter.class);

    @Test
    void porDefectoRegistraTodosLosAdaptadoresSimulados() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(StoreCatalogPort.class);
            assertThat(context).hasSingleBean(ExchangeRatePort.class);
            assertThat(context).hasSingleBean(MockExchangeRateAdapter.class);
            assertThat(context).doesNotHaveBean(SfcExchangeRateAdapter.class);
            assertThat(context).hasSingleBean(PaymentGatewayPort.class);
            assertThat(context).hasSingleBean(EmailPort.class);
        });
    }

    @Test
    void fxRealRegistraAdaptadorDeSuperfinancieraYRetiraElMock() {
        runner.withPropertyValues("tuencargo.integrations.fx=real").run(context -> {
            assertThat(context).hasSingleBean(ExchangeRatePort.class);
            assertThat(context).hasSingleBean(SfcExchangeRateAdapter.class);
            assertThat(context).doesNotHaveBean(MockExchangeRateAdapter.class);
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
