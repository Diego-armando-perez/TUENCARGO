package com.tuencargo.application.ports.in;

import com.tuencargo.domain.model.PreAlert;
import com.tuencargo.domain.model.PreAlertCarrier;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Caso de uso: registrar y consultar las pre-alertas de un cliente. */
public interface PreAlertUseCase {

    PreAlert register(Long userId, RegisterPreAlert command);

    PreAlert get(Long preAlertId, Long userId);

    List<PreAlert> listByUser(Long userId);

    record RegisterPreAlert(String trackingNumber, PreAlertCarrier carrier, String store,
                            String description, BigDecimal declaredValueUsd, BigDecimal weightLb,
                            LocalDate estimatedArrival) {
    }
}
