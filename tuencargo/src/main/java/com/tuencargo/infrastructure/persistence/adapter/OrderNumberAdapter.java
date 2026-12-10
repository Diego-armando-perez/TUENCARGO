package com.tuencargo.infrastructure.persistence.adapter;

import com.tuencargo.application.ports.out.OrderNumberPort;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.infrastructure.persistence.entity.OrderNumberSequenceEntity;
import com.tuencargo.infrastructure.persistence.repository.JpaOrderNumberSequenceRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Adaptador de persistencia: mantiene en base de datos el consecutivo del día
 * y lo reinicia cuando cambia la fecha (UTC).
 */
@Repository
public class OrderNumberAdapter implements OrderNumberPort {

    private static final long SEQUENCE_ID = 1L;
    private static final int MAX_PER_DAY = 9999;
    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;

    private final JpaOrderNumberSequenceRepository sequences;

    public OrderNumberAdapter(JpaOrderNumberSequenceRepository sequences) {
        this.sequences = sequences;
    }

    @Override
    @Transactional
    public String next(Instant now) {
        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();
        OrderNumberSequenceEntity sequence = sequences.findForUpdate()
                .orElseGet(this::startSequence);
        if (!today.equals(sequence.sequenceDate)) {
            sequence.sequenceDate = today;
            sequence.lastValue = 0;
        }
        if (sequence.lastValue >= MAX_PER_DAY) {
            throw new DomainException("Se agotó el consecutivo diario de pedidos");
        }
        sequence.lastValue++;
        return "TC-" + DAY.format(today) + "-"
                + String.format(Locale.ROOT, "%04d", sequence.lastValue);
    }

    private OrderNumberSequenceEntity startSequence() {
        OrderNumberSequenceEntity sequence = new OrderNumberSequenceEntity();
        sequence.id = SEQUENCE_ID;
        sequence.sequenceDate = LocalDate.of(1970, 1, 1);
        sequence.lastValue = 0;
        return sequences.saveAndFlush(sequence);
    }
}
