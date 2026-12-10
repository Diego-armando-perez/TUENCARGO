package com.tuencargo.application.services;

import com.tuencargo.application.ports.in.ExchangeRateUseCase;
import com.tuencargo.application.ports.out.ExchangeRatePort;
import com.tuencargo.application.ports.out.ExchangeRateRepositoryPort;
import com.tuencargo.domain.exception.DomainException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;

/**
 * Servicio de aplicación: consulta la TRM en la fuente externa y guarda la
 * última válida. Si la fuente falla, usa ese valor de respaldo (NFR-05).
 */
@Service
public class ExchangeRateService implements ExchangeRateUseCase {

    private static final Logger log = LoggerFactory.getLogger(ExchangeRateService.class);

    private final ExchangeRatePort source;
    private final ExchangeRateRepositoryPort stored;
    private final Clock clock;

    public ExchangeRateService(ExchangeRatePort source, ExchangeRateRepositoryPort stored,
                               Clock clock) {
        this.source = source;
        this.stored = stored;
        this.clock = clock;
    }

    @Override
    public BigDecimal currentUsdToCop() {
        BigDecimal rate;
        try {
            rate = source.usdToCop();
        } catch (RuntimeException ex) {
            return fallback(ex);
        }
        if (rate == null || rate.signum() <= 0) {
            return fallback(new DomainException("La fuente de TRM devolvió un valor inválido"));
        }
        try {
            stored.save(rate, clock.instant());
        } catch (RuntimeException ex) {
            log.warn("No se pudo guardar la TRM de respaldo: {}", ex.getMessage());
        }
        return rate;
    }

    private BigDecimal fallback(RuntimeException cause) {
        log.warn("La fuente de TRM falló ({}). Se usa la última TRM guardada.", cause.getMessage());
        return stored.lastRate().orElseThrow(() -> new DomainException(
                "No hay TRM disponible: la fuente falló y no existe una TRM anterior guardada"));
    }
}
