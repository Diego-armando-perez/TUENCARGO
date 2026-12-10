package com.tuencargo.infrastructure.persistence.repository;

import com.tuencargo.infrastructure.persistence.entity.ExchangeRateEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaExchangeRateRepository extends JpaRepository<ExchangeRateEntity, Integer> {
}
