package com.tuencargo.infrastructure.web;

import com.tuencargo.application.ports.in.PreAlertUseCase;
import com.tuencargo.domain.model.PreAlertCarrier;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Datos del formulario de pre-alerta. Las reglas de presentación se validan
 * aquí y las reglas del negocio en el dominio.
 */
public class PreAlertForm {

    @NotBlank(message = "Ingresa el número de guía")
    @Size(min = 5, max = 60, message = "La guía debe tener entre 5 y 60 caracteres")
    @Pattern(regexp = "[A-Za-z0-9-]+", message = "La guía solo admite letras, números y guiones")
    private String trackingNumber;

    @NotNull(message = "Selecciona la transportadora")
    private PreAlertCarrier carrier;

    @NotBlank(message = "Ingresa la tienda donde compraste")
    @Size(min = 2, max = 80, message = "La tienda debe tener entre 2 y 80 caracteres")
    private String store;

    @NotBlank(message = "Describe el paquete")
    @Size(min = 3, max = 300, message = "La descripción debe tener entre 3 y 300 caracteres")
    private String description;

    @DecimalMin(value = "0.01", message = "El valor debe ser mayor que cero")
    @Digits(integer = 12, fraction = 2, message = "Usa máximo dos decimales")
    private BigDecimal declaredValueUsd;

    @DecimalMin(value = "0.001", message = "El peso debe ser mayor que cero")
    @Digits(integer = 8, fraction = 3, message = "Usa máximo tres decimales")
    private BigDecimal weightLb;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate estimatedArrival;

    public PreAlertUseCase.RegisterPreAlert toCommand() {
        return new PreAlertUseCase.RegisterPreAlert(trackingNumber, carrier, store, description,
                declaredValueUsd, weightLb, estimatedArrival);
    }

    public String getTrackingNumber() {
        return trackingNumber;
    }

    public void setTrackingNumber(String trackingNumber) {
        this.trackingNumber = trackingNumber;
    }

    public PreAlertCarrier getCarrier() {
        return carrier;
    }

    public void setCarrier(PreAlertCarrier carrier) {
        this.carrier = carrier;
    }

    public String getStore() {
        return store;
    }

    public void setStore(String store) {
        this.store = store;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getDeclaredValueUsd() {
        return declaredValueUsd;
    }

    public void setDeclaredValueUsd(BigDecimal declaredValueUsd) {
        this.declaredValueUsd = declaredValueUsd;
    }

    public BigDecimal getWeightLb() {
        return weightLb;
    }

    public void setWeightLb(BigDecimal weightLb) {
        this.weightLb = weightLb;
    }

    public LocalDate getEstimatedArrival() {
        return estimatedArrival;
    }

    public void setEstimatedArrival(LocalDate estimatedArrival) {
        this.estimatedArrival = estimatedArrival;
    }
}
