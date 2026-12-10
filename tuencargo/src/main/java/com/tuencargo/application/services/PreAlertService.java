package com.tuencargo.application.services;

import com.tuencargo.application.ports.in.NotificationUseCase;
import com.tuencargo.application.ports.in.PreAlertUseCase;
import com.tuencargo.application.ports.out.PreAlertRepositoryPort;
import com.tuencargo.application.ports.out.UserRepositoryPort;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.domain.exception.NotFoundException;
import com.tuencargo.domain.model.PreAlert;
import com.tuencargo.domain.model.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Locale;

/**
 * Servicio de aplicación: registra la pre-alerta, evita guías repetidas por
 * usuario y avisa al cliente en su buzón.
 */
@Service
public class PreAlertService implements PreAlertUseCase {

    private final PreAlertRepositoryPort preAlerts;
    private final UserRepositoryPort users;
    private final NotificationUseCase notifications;
    private final Clock clock;

    public PreAlertService(PreAlertRepositoryPort preAlerts, UserRepositoryPort users,
                           NotificationUseCase notifications, Clock clock) {
        this.preAlerts = preAlerts;
        this.users = users;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Override
    @Transactional
    public PreAlert register(Long userId, RegisterPreAlert command) {
        User user = users.findById(userId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        String tracking = command.trackingNumber() == null ? ""
                : command.trackingNumber().trim().toUpperCase(Locale.ROOT);
        if (preAlerts.existsByUserIdAndTrackingNumber(userId, tracking)) {
            throw new DomainException("Ya registraste una pre-alerta con la guía " + tracking);
        }
        PreAlert preAlert = PreAlert.create(userId, tracking, command.carrier(), command.store(),
                command.description(), command.declaredValueUsd(), command.weightLb(),
                command.estimatedArrival(), clock.instant());
        PreAlert saved = preAlerts.save(preAlert);
        notifications.notifyUser(userId, user.email(),
                "Pre-alerta " + saved.trackingNumber() + " registrada",
                "Registramos tu pre-alerta de " + saved.store() + " con "
                        + saved.carrier().label()
                        + ". Te avisaremos cuando llegue a la bodega.",
                "PREALERTA");
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public PreAlert get(Long preAlertId, Long userId) {
        PreAlert preAlert = preAlerts.findById(preAlertId)
                .orElseThrow(() -> new NotFoundException("La pre-alerta no existe"));
        if (!preAlert.userId().equals(userId)) {
            throw new NotFoundException("La pre-alerta no existe");
        }
        return preAlert;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PreAlert> listByUser(Long userId) {
        return preAlerts.findByUserId(userId);
    }
}
