package com.tuencargo.infrastructure.adapter.fx;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DatosAbiertosExchangeRateAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-10T15:30:00Z");

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void consultaLaTrmVigenteYLaDevuelve() throws IOException {
        DatosAbiertosExchangeRateAdapter adapter = adapter(200,
                "[{\"valor\":\"3486.37\",\"unidad\":\"COP\","
                        + "\"vigenciadesde\":\"2026-12-10T00:00:00.000\","
                        + "\"vigenciahasta\":\"2026-12-10T00:00:00.000\"}]");

        assertEquals(new BigDecimal("3486.37"), adapter.usdToCop());
    }

    @Test
    void unaRespuestaVaciaLanzaErrorParaActivarElRespaldo() throws IOException {
        DatosAbiertosExchangeRateAdapter adapter = adapter(200, "[]");

        assertThrows(IllegalStateException.class, adapter::usdToCop);
    }

    @Test
    void unEstadoHttpDistintoDe200LanzaError() throws IOException {
        DatosAbiertosExchangeRateAdapter adapter = adapter(503, "{\"error\":\"sin servicio\"}");

        assertThrows(IllegalStateException.class, adapter::usdToCop);
    }

    @Test
    void unValorNoNumericoLanzaError() throws IOException {
        DatosAbiertosExchangeRateAdapter adapter = adapter(200,
                "[{\"valor\":\"no-es-un-numero\"}]");

        assertThrows(IllegalStateException.class, adapter::usdToCop);
    }

    @Test
    void unValorCeroLanzaError() throws IOException {
        DatosAbiertosExchangeRateAdapter adapter = adapter(200, "[{\"valor\":\"0\"}]");

        assertThrows(IllegalStateException.class, adapter::usdToCop);
    }

    private DatosAbiertosExchangeRateAdapter adapter(int status, String body)
            throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/resource/32sa-8pi3.json", exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort()
                + "/resource/32sa-8pi3.json";
        return new DatosAbiertosExchangeRateAdapter(new ObjectMapper(),
                Clock.fixed(NOW, ZoneOffset.UTC), url, 5);
    }
}
