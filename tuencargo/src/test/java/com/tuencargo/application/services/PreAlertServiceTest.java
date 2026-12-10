package com.tuencargo.application.services;

import com.tuencargo.application.ports.in.NotificationUseCase;
import com.tuencargo.application.ports.in.PreAlertUseCase;
import com.tuencargo.application.ports.out.PreAlertRepositoryPort;
import com.tuencargo.application.ports.out.UserRepositoryPort;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.domain.exception.NotFoundException;
import com.tuencargo.domain.model.PreAlert;
import com.tuencargo.domain.model.PreAlertCarrier;
import com.tuencargo.domain.model.PreAlertStatus;
import com.tuencargo.domain.model.Role;
import com.tuencargo.domain.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PreAlertServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T15:30:00Z");
    private static final Long USER_ID = 7L;

    private PreAlertRepositoryPort preAlerts;
    private UserRepositoryPort users;
    private NotificationUseCase notifications;
    private PreAlertService service;

    @BeforeEach
    void setUp() {
        preAlerts = mock(PreAlertRepositoryPort.class);
        users = mock(UserRepositoryPort.class);
        notifications = mock(NotificationUseCase.class);
        service = new PreAlertService(preAlerts, users, notifications,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void registraNormalizaLaGuiaYAvisaAlCliente() {
        when(users.findById(USER_ID)).thenReturn(Optional.of(user()));
        when(preAlerts.existsByUserIdAndTrackingNumber(USER_ID, "1Z999AA10123456784"))
                .thenReturn(false);
        when(preAlerts.save(any())).thenAnswer(invocation -> {
            PreAlert preAlert = invocation.getArgument(0);
            return preAlert.withId(11L);
        });

        PreAlert created = service.register(USER_ID,
                new PreAlertUseCase.RegisterPreAlert(" 1z999aa10123456784 ", PreAlertCarrier.UPS,
                        "Amazon US", "Audífonos", new BigDecimal("100.00"),
                        new BigDecimal("2.0"), LocalDate.of(2026, 12, 20)));

        assertEquals(11L, created.id());
        assertEquals("1Z999AA10123456784", created.trackingNumber());
        assertEquals(PreAlertStatus.PENDIENTE, created.status());
        assertEquals(NOW, created.createdAt());
        verify(notifications).notifyUser(eq(USER_ID), eq("cliente@tuencargo.test"),
                anyString(), anyString(), eq("PREALERTA"));
    }

    @Test
    void rechazaGuiaRepetidaDelMismoUsuario() {
        when(users.findById(USER_ID)).thenReturn(Optional.of(user()));
        when(preAlerts.existsByUserIdAndTrackingNumber(USER_ID, "1Z999AA10123456784"))
                .thenReturn(true);

        assertThrows(DomainException.class, () -> service.register(USER_ID,
                new PreAlertUseCase.RegisterPreAlert("1Z999AA10123456784", PreAlertCarrier.UPS,
                        "Amazon US", "Audífonos", null, null, null)));

        verify(preAlerts, never()).save(any());
        verify(notifications, never()).notifyUser(anyLong(), anyString(), anyString(),
                anyString(), anyString());
    }

    @Test
    void exigeUnUsuarioExistente() {
        when(users.findById(USER_ID)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.register(USER_ID,
                new PreAlertUseCase.RegisterPreAlert("1Z999AA10123456784", PreAlertCarrier.UPS,
                        "Amazon US", "Audífonos", null, null, null)));
    }

    @Test
    void consultarUnaPreAlertaAjenaSeComportaComoInexistente() {
        when(preAlerts.findById(3L)).thenReturn(Optional.of(preAlert(3L, 99L)));

        assertThrows(NotFoundException.class, () -> service.get(3L, USER_ID));
    }

    @Test
    void listaSoloLasPreAlertasDelUsuario() {
        when(preAlerts.findByUserId(USER_ID)).thenReturn(List.of(preAlert(1L, USER_ID)));

        List<PreAlert> result = service.listByUser(USER_ID);

        assertEquals(1, result.size());
        assertEquals(USER_ID, result.get(0).userId());
    }

    private static User user() {
        return User.registered("Cliente Demo", "cliente@tuencargo.test", "hash", Role.USER,
                "TU-000007, Miami", NOW);
    }

    private static PreAlert preAlert(Long id, Long userId) {
        return new PreAlert(id, userId, "1Z999AA10123456784", PreAlertCarrier.UPS, "Amazon US",
                "Audífonos", null, null, null, PreAlertStatus.PENDIENTE, NOW);
    }
}
