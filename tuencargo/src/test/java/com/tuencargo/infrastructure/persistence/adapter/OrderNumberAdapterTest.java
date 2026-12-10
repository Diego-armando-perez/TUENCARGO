package com.tuencargo.infrastructure.persistence.adapter;

import com.tuencargo.infrastructure.persistence.entity.OrderNumberSequenceEntity;
import com.tuencargo.infrastructure.persistence.repository.JpaOrderNumberSequenceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Import(OrderNumberAdapter.class)
class OrderNumberAdapterTest {

    @Autowired
    private OrderNumberAdapter adapter;

    @Autowired
    private JpaOrderNumberSequenceRepository sequences;

    @Test
    void reiniciaElConsecutivoCuandoCambiaElDia() {
        OrderNumberSequenceEntity row = new OrderNumberSequenceEntity();
        row.id = 1L;
        row.sequenceDate = LocalDate.of(2026, 12, 8);
        row.lastValue = 7;
        sequences.save(row);

        Instant first = Instant.parse("2026-12-09T10:00:00Z");
        assertEquals("TC-20261209-0001", adapter.next(first));
        assertEquals("TC-20261209-0002", adapter.next(first.plusSeconds(60)));
        assertEquals("TC-20261210-0001", adapter.next(Instant.parse("2026-12-10T00:00:01Z")));
    }

    @Test
    void creaLaFilaDelContadorSiNoExiste() {
        assertEquals("TC-20261209-0001",
                adapter.next(Instant.parse("2026-12-09T10:00:00Z")));
    }
}
