package com.tuencargo.domain.model;

/**
 * Transportadora que trae el paquete al casillero.
 */
public enum PreAlertCarrier {
    AMAZON("Amazon"),
    USPS("USPS"),
    UPS("UPS"),
    FEDEX("FedEx"),
    DHL("DHL"),
    OTHER("Otro");

    private final String label;

    PreAlertCarrier(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
