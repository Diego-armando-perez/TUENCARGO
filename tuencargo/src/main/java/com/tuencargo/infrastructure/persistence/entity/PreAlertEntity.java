package com.tuencargo.infrastructure.persistence.entity;

import com.tuencargo.domain.model.PreAlertCarrier;
import com.tuencargo.domain.model.PreAlertStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "pre_alerts",
        uniqueConstraints = @UniqueConstraint(name = "uq_pre_alerts_user_tracking",
                columnNames = {"user_id", "tracking_number"}))
public class PreAlertEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long userId;

    @Column(nullable = false, length = 60)
    public String trackingNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    public PreAlertCarrier carrier;

    @Column(nullable = false, length = 80)
    public String store;

    @Column(nullable = false, length = 300)
    public String description;

    @Column(precision = 14, scale = 2)
    public BigDecimal declaredValueUsd;

    @Column(precision = 10, scale = 3)
    public BigDecimal weightLb;

    public LocalDate estimatedArrival;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public PreAlertStatus status;

    @Column(nullable = false)
    public Instant createdAt;
}
