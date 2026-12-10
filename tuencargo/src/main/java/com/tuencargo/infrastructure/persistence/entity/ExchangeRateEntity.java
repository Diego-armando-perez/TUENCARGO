package com.tuencargo.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Fila única (id = 1) con la última TRM válida para usar como respaldo.
 */
@Entity
@Table(name = "exchange_rates")
public class ExchangeRateEntity {

    @Id
    public Integer id;

    @Column(nullable = false, precision = 12, scale = 2)
    public BigDecimal usdCop;

    @Column(nullable = false)
    public Instant updatedAt;
}
