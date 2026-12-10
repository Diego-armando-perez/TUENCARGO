package com.tuencargo.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;

/**
 * Contador diario de pedidos. La fila única (id = 1) se bloquea al generar
 * el consecutivo para que dos peticiones simultáneas no repitan el número.
 */
@Entity
@Table(name = "order_number_sequence")
public class OrderNumberSequenceEntity {

    @Id
    public Long id;

    @Column(nullable = false)
    public LocalDate sequenceDate;

    @Column(nullable = false)
    public int lastValue;
}
