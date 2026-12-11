package com.tuencargo.application.services;

import com.tuencargo.application.ports.out.EmailPort;
import com.tuencargo.application.ports.out.NotificationRepositoryPort;
import com.tuencargo.domain.model.Notification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T15:30:00Z");

    private NotificationRepositoryPort notifications;
    private EmailPort email;
    private NotificationService service;

    @BeforeEach
    void setUp() {
        notifications = mock(NotificationRepositoryPort.class);
        email = mock(EmailPort.class);
        service = new NotificationService(notifications, email, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void enviaCorreoYGuardaCopiaEnElBuzon() {
        service.notifyUser(1L, "cliente@tuencargo.com", "Asunto", "Mensaje", "PEDIDO");

        verify(email).send("cliente@tuencargo.com", "Asunto", "Mensaje");
        verify(notifications).save(argThat(n ->
                Long.valueOf(1L).equals(n.userId())
                        && "Asunto".equals(n.subject())
                        && "PEDIDO".equals(n.category())
                        && NOW.equals(n.createdAt())));
    }

    @Test
    void siFallaElCorreoIgualGuardaLaNotificacionEnElBuzon() {
        doThrow(new IllegalStateException("SMTP caído"))
                .when(email).send("cliente@tuencargo.com", "Asunto", "Mensaje");

        service.notifyUser(1L, "cliente@tuencargo.com", "Asunto", "Mensaje", "PAGO");

        verify(notifications).save(argThat(n -> "PAGO".equals(n.category())));
    }

    @Test
    void listaPorUsuarioYListaTodas() {
        Notification item = new Notification(1L, 7L, "a@b.co", "S", "B", "PEDIDO", NOW);
        when(notifications.findByUserId(7L)).thenReturn(List.of(item));
        when(notifications.findAll()).thenReturn(List.of(item));

        assertEquals(1, service.listByUser(7L).size());
        assertEquals(1, service.listAll().size());
    }
}
