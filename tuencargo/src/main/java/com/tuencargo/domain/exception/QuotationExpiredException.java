package com.tuencargo.domain.exception;

/**
 * La cotización venció. Se distingue de otras reglas porque el servicio debe
 * conservar el cambio de estado a VENCIDA aunque la operación termine en error.
 */
public class QuotationExpiredException extends DomainException {

    public QuotationExpiredException(String message) {
        super(message);
    }
}
