package com.tuencargo.infrastructure.web;

import com.tuencargo.domain.exception.DomainException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AdminControllerTest {

    @Test
    void elPesoAceptaPuntoDecimalSinConvertirloEnMiles() {
        assertEquals(new BigDecimal("3.0"), AdminController.decimalValue("3.0", "peso real"));
        assertEquals(new BigDecimal("2.5"), AdminController.decimalValue("2,5", "peso real"));
    }

    @Test
    void elDineroSigueInterpretandoElPuntoComoMiles() {
        assertEquals(new BigDecimal("28000"), AdminController.decimal("28.000", "precio"));
        assertEquals(new BigDecimal("15000.50"), AdminController.decimal("15.000,50", "precio"));
    }

    @Test
    void rechazaValoresVaciosOInvalidos() {
        assertThrows(DomainException.class, () -> AdminController.decimalValue(" ", "peso real"));
        assertThrows(DomainException.class, () -> AdminController.decimalValue("tres", "peso real"));
    }
}
