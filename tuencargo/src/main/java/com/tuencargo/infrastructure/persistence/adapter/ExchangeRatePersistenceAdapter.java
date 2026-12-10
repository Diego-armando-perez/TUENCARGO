package com.tuencargo.infrastructure.persistence.adapter;

import com.tuencargo.application.ports.out.ExchangeRateRepositoryPort;
import com.tuencargo.infrastructure.persistence.entity.ExchangeRateEntity;
import com.tuencargo.infrastructure.persistence.repository.JpaExchangeRateRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

@Repository
@Transactional
public class ExchangeRatePersistenceAdapter implements ExchangeRateRepositoryPort {

    private static final int SINGLE_ROW = 1;

    private final JpaExchangeRateRepository repository;

    public ExchangeRatePersistenceAdapter(JpaExchangeRateRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BigDecimal> lastRate() {
        return repository.findById(SINGLE_ROW).map(entity -> entity.usdCop);
    }

    @Override
    public void save(BigDecimal rate, Instant at) {
        ExchangeRateEntity entity = repository.findById(SINGLE_ROW)
                .orElseGet(ExchangeRateEntity::new);
        entity.id = SINGLE_ROW;
        entity.usdCop = rate;
        entity.updatedAt = at;
        repository.save(entity);
    }
}
