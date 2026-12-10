package com.tuencargo.application.ports.in;

import java.math.BigDecimal;

/**
 * Caso de uso: entrega la TRM vigente para cotizar, con respaldo local si la
 * fuente externa falla.
 */
public interface ExchangeRateUseCase {

    BigDecimal currentUsdToCop();
}
