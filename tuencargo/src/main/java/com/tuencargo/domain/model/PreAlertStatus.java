package com.tuencargo.domain.model;

public enum PreAlertStatus {
    PENDIENTE,
    RECIBIDA;

    public String label() {
        return switch (this) {
            case PENDIENTE -> "Pendiente";
            case RECIBIDA -> "Recibida";
        };
    }
}
