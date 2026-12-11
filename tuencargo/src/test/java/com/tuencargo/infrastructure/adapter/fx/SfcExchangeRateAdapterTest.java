package com.tuencargo.infrastructure.adapter.fx;

import com.sun.net.httpserver.HttpServer;
import com.tuencargo.application.ports.out.ExchangeRateRepositoryPort;
import com.tuencargo.application.services.ExchangeRateService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SfcExchangeRateAdapterTest {

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void consultaYRedondeaLaTrmOficialDesdeJsonDeDatosAbiertos() throws Exception {
        String body = """
                [{"valor":"3950.256","unidad":"COP",
                  "vigenciadesde":"2026-12-10T00:00:00.000",
                  "vigenciahasta":"2026-12-10T00:00:00.000"}]
                """;
        String url = startServer(200, body, new AtomicInteger());
        SfcExchangeRateAdapter adapter = new SfcExchangeRateAdapter(
                url, 2000, 60, Clock.fixed(Instant.parse("2026-12-11T12:00:00Z"), ZoneOffset.UTC));

        assertEquals(new BigDecimal("3950.26"), adapter.usdToCop());
    }

    @Test
    void cacheaLaTrmDuranteElTtlYRefrescaCuandoVence() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<String> payload = new AtomicReference<>(
                "[{\"valor\":\"4010.50\",\"vigenciadesde\":\"2026-12-10\",\"vigenciahasta\":\"2026-12-10\"}]");

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/trm", exchange -> {
            calls.incrementAndGet();
            byte[] bytes = payload.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/trm";

        MutableClock clock = new MutableClock(Instant.parse("2026-12-11T12:00:00Z"));
        SfcExchangeRateAdapter adapter = new SfcExchangeRateAdapter(url, 2000, 60, clock);

        assertEquals(new BigDecimal("4010.50"), adapter.usdToCop());
        assertEquals(1, calls.get());

        // Dentro del TTL no consulta la API de nuevo
        payload.set("[{\"valor\":\"4150.00\"}]");
        clock.advance(Duration.ofMinutes(30));
        assertEquals(new BigDecimal("4010.50"), adapter.usdToCop());
        assertEquals(1, calls.get());

        // Vencido el TTL vuelve a consultar
        clock.advance(Duration.ofMinutes(31));
        assertEquals(new BigDecimal("4150.00"), adapter.usdToCop());
        assertEquals(2, calls.get());
    }

    @Test
    void fallaSiLaRespuestaEstaVaciaOContieneValorInvalido() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-11T12:00:00Z"), ZoneOffset.UTC);

        String emptyUrl = startServer(200, "[]", new AtomicInteger());
        SfcExchangeRateAdapter emptyAdapter = new SfcExchangeRateAdapter(emptyUrl, 2000, 0, clock);
        assertThrows(IllegalStateException.class, emptyAdapter::usdToCop);
        server.stop(0);

        String invalidUrl = startServer(200, "[{\"valor\":\"no-numero\"}]", new AtomicInteger());
        SfcExchangeRateAdapter invalidAdapter = new SfcExchangeRateAdapter(invalidUrl, 2000, 0, clock);
        assertThrows(IllegalStateException.class, invalidAdapter::usdToCop);
        server.stop(0);

        String zeroUrl = startServer(200, "[{\"valor\":\"0\"}]", new AtomicInteger());
        SfcExchangeRateAdapter zeroAdapter = new SfcExchangeRateAdapter(zeroUrl, 2000, 0, clock);
        assertThrows(IllegalStateException.class, zeroAdapter::usdToCop);
    }

    @Test
    void siLaApiFallaExchangeRateServiceUsaElRespaldoGuardado() throws Exception {
        String url = startServer(500, "{\"error\":\"unavailable\"}", new AtomicInteger());
        Clock clock = Clock.fixed(Instant.parse("2026-12-11T12:00:00Z"), ZoneOffset.UTC);
        SfcExchangeRateAdapter adapter = new SfcExchangeRateAdapter(url, 2000, 0, clock);

        ExchangeRateRepositoryPort stored = mock(ExchangeRateRepositoryPort.class);
        when(stored.lastRate()).thenReturn(Optional.of(new BigDecimal("4100.00")));
        ExchangeRateService service = new ExchangeRateService(adapter, stored, clock);

        assertEquals(new BigDecimal("4100.00"), service.currentUsdToCop());
    }

    private String startServer(int status, String body, AtomicInteger calls) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/trm", exchange -> {
            calls.incrementAndGet();
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/trm";
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advance(Duration duration) {
            this.current = this.current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
