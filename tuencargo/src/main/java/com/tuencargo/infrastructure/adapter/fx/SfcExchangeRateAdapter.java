package com.tuencargo.infrastructure.adapter.fx;

import com.tuencargo.application.ports.out.ExchangeRatePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Adaptador real de la TRM oficial (Superintendencia Financiera de Colombia via Datos Abiertos).
 * Usa timeouts cortos y cache en memoria; si la fuente falla, ExchangeRateService cae al respaldo en BD (NFR-05).
 */
@Component
@ConditionalOnProperty(prefix = "tuencargo.integrations", name = "fx", havingValue = "real")
public class SfcExchangeRateAdapter implements ExchangeRatePort {

    public static final String DEFAULT_API_URL =
            "https://www.datos.gov.co/resource/mcec-87by.json?$order=vigenciahasta%20DESC&$limit=1";

    private static final Logger log = LoggerFactory.getLogger(SfcExchangeRateAdapter.class);
    private static final ParameterizedTypeReference<List<Map<String, Object>>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient restClient;
    private final URI apiUri;
    private final Duration cacheTtl;
    private final Clock clock;
    private final AtomicReference<CachedRate> cache = new AtomicReference<>();

    public SfcExchangeRateAdapter(
            @Value("${tuencargo.fx.api-url:" + DEFAULT_API_URL + "}") String apiUrl,
            @Value("${tuencargo.fx.timeout-ms:3000}") long timeoutMs,
            @Value("${tuencargo.fx.cache-minutes:360}") long cacheMinutes,
            Clock clock) {
        this.apiUri = URI.create(apiUrl.trim());
        Duration timeout = Duration.ofMillis(Math.max(500L, timeoutMs));
        this.cacheTtl = Duration.ofMinutes(Math.max(0L, cacheMinutes));
        this.clock = clock;

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public BigDecimal usdToCop() {
        Instant now = clock.instant();
        CachedRate current = cache.get();
        if (current != null && !cacheTtl.isZero() && now.isBefore(current.expiresAt())) {
            return current.rate();
        }

        BigDecimal rate = fetchFromApi();
        if (!cacheTtl.isZero()) {
            cache.set(new CachedRate(rate, now.plus(cacheTtl)));
        }
        return rate;
    }

    private BigDecimal fetchFromApi() {
        List<Map<String, Object>> rows = restClient.get()
                .uri(apiUri)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(RESPONSE_TYPE);

        if (rows == null || rows.isEmpty()) {
            throw new IllegalStateException("La API de TRM devolvió una respuesta vacía");
        }
        Map<String, Object> latest = rows.get(0);
        Object rawValue = latest == null ? null : latest.get("valor");
        if (rawValue == null) {
            throw new IllegalStateException("La respuesta de la API de TRM no contiene el campo 'valor'");
        }

        BigDecimal parsed;
        try {
            parsed = new BigDecimal(rawValue.toString().trim()).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("Valor de TRM inválido recibido desde la API: " + rawValue, ex);
        }
        if (parsed.signum() <= 0) {
            throw new IllegalStateException("La API de TRM devolvió un valor no positivo: " + parsed);
        }

        log.info("TRM oficial consultada desde Superfinanciera: {} COP/USD (vigencia {} a {})",
                parsed, latest.get("vigenciadesde"), latest.get("vigenciahasta"));
        return parsed;
    }

    private record CachedRate(BigDecimal rate, Instant expiresAt) {
    }
}
