package com.tuencargo.infrastructure.persistence.adapter;

import com.tuencargo.application.ports.out.PreAlertRepositoryPort;
import com.tuencargo.domain.exception.NotFoundException;
import com.tuencargo.domain.model.PreAlert;
import com.tuencargo.infrastructure.persistence.entity.PreAlertEntity;
import com.tuencargo.infrastructure.persistence.repository.JpaPreAlertRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
@Transactional
public class PreAlertPersistenceAdapter implements PreAlertRepositoryPort {

    private final JpaPreAlertRepository repository;

    public PreAlertPersistenceAdapter(JpaPreAlertRepository repository) {
        this.repository = repository;
    }

    @Override
    public PreAlert save(PreAlert preAlert) {
        PreAlertEntity entity;
        if (preAlert.id() == null) {
            entity = new PreAlertEntity();
        } else {
            entity = repository.findById(preAlert.id())
                    .orElseThrow(() -> new NotFoundException("La pre-alerta no existe"));
        }
        entity.userId = preAlert.userId();
        entity.trackingNumber = preAlert.trackingNumber();
        entity.carrier = preAlert.carrier();
        entity.store = preAlert.store();
        entity.description = preAlert.description();
        entity.declaredValueUsd = preAlert.declaredValueUsd();
        entity.weightLb = preAlert.weightLb();
        entity.estimatedArrival = preAlert.estimatedArrival();
        entity.status = preAlert.status();
        entity.createdAt = preAlert.createdAt();
        return toDomain(repository.save(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PreAlert> findById(Long id) {
        return repository.findById(id).map(PreAlertPersistenceAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PreAlert> findByUserId(Long userId) {
        return repository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(PreAlertPersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByUserIdAndTrackingNumber(Long userId, String trackingNumber) {
        return repository.existsByUserIdAndTrackingNumber(userId, trackingNumber);
    }

    private static PreAlert toDomain(PreAlertEntity entity) {
        return new PreAlert(entity.id, entity.userId, entity.trackingNumber, entity.carrier,
                entity.store, entity.description, entity.declaredValueUsd, entity.weightLb,
                entity.estimatedArrival, entity.status, entity.createdAt);
    }
}
