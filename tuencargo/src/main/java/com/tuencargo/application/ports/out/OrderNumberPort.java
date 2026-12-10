package com.tuencargo.application.ports.out;

import java.time.Instant;

/**
 * Puerto de salida: entrega el consecutivo diario del número de pedido
 * con formato TC-AAAAMMDD-NNNN.
 */
public interface OrderNumberPort {

    String next(Instant now);
}
