package com.tuencargo.application.ports.out;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/**
 * Puerto de salida para recordar la última TRM válida entre reinicios.
 */
public interface ExchangeRateRepositoryPort {

    Optional<BigDecimal> lastRate();

    void save(BigDecimal rate, Instant at);
}
