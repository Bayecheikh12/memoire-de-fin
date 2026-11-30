package com.snsecurity.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class NotificationServiceTest {

    private final JavaMailSender sender = mock(JavaMailSender.class);

    @SuppressWarnings("unchecked")
    private NotificationService service(boolean actives) {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        org.mockito.Mockito.when(provider.getIfAvailable()).thenReturn(sender);
        return new NotificationService(provider, actives, "no-reply@mairie.sn", "https://sn-security.sn",
                "Thiaroye-sur-Mer");
    }

    private NotificationCitoyen resolu() {
        return new NotificationCitoyen(NotificationCitoyen.Type.STATUT_CHANGE, "awa@example.com", "Awa Diop",
                "042/2026", "Lampadaire en panne", "Résolu", "Lampadaire remplacé.");
    }

    @Test
    void envoie_unMailAvecStatutReponseEtLienDeSuivi() {
        service(true).envoyer(resolu());

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(captor.capture());
        SimpleMailMessage m = captor.getValue();
        assertThat(m.getTo()).containsExactly("awa@example.com");
        assertThat(m.getSubject()).contains("042/2026").contains("Résolu");
        assertThat(m.getText()).contains("Bonjour Awa Diop").contains("mairie de Thiaroye-sur-Mer").contains("Lampadaire remplacé.")
                .contains("https://sn-security.sn/suivi?reference=042%2F2026");
    }

    @Test
    void nEnvoieRien_quandLesNotificationsSontDesactivees() {
        service(false).envoyer(resolu());
        verifyNoInteractions(sender);
    }

    @Test
    void uneErreurSmtp_nestPasPropagee() {
        doThrow(new MailSendException("SMTP indisponible")).when(sender).send(any(SimpleMailMessage.class));
        service(true).envoyer(resolu());
        // aucune exception : le signalement reste enregistre
    }
}
