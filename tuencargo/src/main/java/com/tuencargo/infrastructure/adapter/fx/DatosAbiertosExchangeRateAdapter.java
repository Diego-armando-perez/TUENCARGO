package com.tuencargo.infrastructure.adapter.fx;

import com.tuencargo.application.ports.out.ExchangeRatePort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Adaptador real de la TRM.
 *
 * Consulta el conjunto de datos oficial "Tasa de Cambio Representativa del
 * Mercado" que la Superintendencia Financiera publica en datos.gov.co. No
 * requiere credenciales. Si la fuente falla, lanza una excepción para que
 * {@code ExchangeRateService} use la última TRM guardada.
 */
@Component
@ConditionalOnProperty(prefix = "tuencargo.integrations", name = "fx",
        havingValue = "datos-abiertos")
public class DatosAbiertosExchangeRateAdapter implements ExchangeRatePort {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    private final ObjectMapper mapper;
    private final Clock clock;
    private final String url;
    private final Duration timeout;
    private final HttpClient client;

    public DatosAbiertosExchangeRateAdapter(
            ObjectMapper mapper,
            Clock clock,
            @Value("${tuencargo.fx.datos-abiertos.url:https://www.datos.gov.co/resource/32sa-8pi3.json}")
            String url,
            @Value("${tuencargo.fx.datos-abiertos.timeout-seconds:10}") long timeoutSeconds) {
        this.mapper = mapper;
        this.clock = clock;
        this.url = url;
        this.timeout = Duration.ofSeconds(timeoutSeconds);
        this.client = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    @Override
    public BigDecimal usdToCop() {
        LocalDate today = LocalDate.now(clock.withZone(BOGOTA));
        String where = "vigenciadesde <= '" + today + "T00:00:00.000' AND "
                + "vigenciahasta >= '" + today + "T00:00:00.000'";
        URI uri = URI.create(url + "?$where=" + encode(where) + "&$limit=1");
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(timeout)
                .header("Accept", "application/json")
                .GET()
                .build();
        try {
            HttpResponse<String> response = client.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new IllegalStateException(
                        "La fuente de TRM respondió HTTP " + response.statusCode());
            }
            JsonNode rows = mapper.readTree(response.body());
            if (rows == null || !rows.isArray() || rows.isEmpty()) {
                throw new IllegalStateException(
                        "La fuente de TRM no tiene valor para " + today);
            }
            JsonNode value = rows.get(0).get("valor");
            if (value == null || value.asText().isBlank()) {
                throw new IllegalStateException(
                        "La fuente de TRM no trajo el campo valor");
            }
            BigDecimal rate = new BigDecimal(value.asText().trim());
            if (rate.signum() <= 0) {
                throw new IllegalStateException(
                        "La fuente de TRM devolvió un valor inválido: " + rate);
            }
            return rate;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Se interrumpió la consulta de la TRM", ex);
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo consultar la TRM: " + ex.getMessage(), ex);
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("La fuente de TRM devolvió un valor no numérico", ex);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
