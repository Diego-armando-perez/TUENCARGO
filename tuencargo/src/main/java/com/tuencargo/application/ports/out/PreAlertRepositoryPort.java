package com.tuencargo.application.ports.out;

import com.tuencargo.domain.model.PreAlert;

import java.util.List;
import java.util.Optional;

/** Puerto de salida: persistencia de pre-alertas. */
public interface PreAlertRepositoryPort {

    PreAlert save(PreAlert preAlert);

    Optional<PreAlert> findById(Long id);

    List<PreAlert> findByUserId(Long userId);

    boolean existsByUserIdAndTrackingNumber(Long userId, String trackingNumber);
}
