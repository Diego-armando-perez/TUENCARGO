package com.tuencargo.application.ports.in;

import com.tuencargo.domain.model.User;

/** Caso de uso: registro, activación por enlace e identificación de usuarios. */
public interface AuthUseCase {

    Registration register(String fullName, String email, String rawPassword);

    User verify(String verificationToken);

    User getByEmail(String email);

    /**
     * Resultado del registro: la cuenta pendiente y el token en claro que se
     * envía por correo (solo se muestra en desarrollo).
     */
    record Registration(User user, String verificationToken) {
    }
}
