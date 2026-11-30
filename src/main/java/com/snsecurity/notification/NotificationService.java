package com.snsecurity.notification;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

// Envoie un e-mail au citoyen quand son signalement est recu, puis a chaque
// changement de statut. Seuls les citoyens non anonymes ayant laisse une
// adresse e-mail sont prevenus.
// - L'envoi a lieu APRES le commit : si l'enregistrement echoue, aucun mail.
// - Il est asynchrone : un serveur SMTP lent ne bloque pas le citoyen.
// - Une erreur d'envoi est seulement journalisee : elle n'annule jamais
//   le signalement ni le changement de statut.
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final boolean actives;
    private final String expediteur;
    private final String urlSite;
    private final String commune;

    public NotificationService(ObjectProvider<JavaMailSender> mailSender,
            @Value("${app.notifications.actives:false}") boolean actives,
            @Value("${app.notifications.expediteur:no-reply@sn-security.local}") String expediteur,
            @Value("${app.url-site:http://localhost:8080}") String urlSite,
            @Value("${app.commune.nom:Thiaroye-sur-Mer}") String commune) {
        this.mailSender = mailSender;
        this.actives = actives;
        this.expediteur = expediteur;
        this.urlSite = urlSite;
        this.commune = commune;
    }

    @Async
    @TransactionalEventListener(fallbackExecution = true)
    public void envoyer(NotificationCitoyen n) {
        if (!actives || n.email() == null || n.email().isBlank()) {
            return;
        }
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            log.warn("Notifications actives mais aucun serveur SMTP configure (spring.mail.host).");
            return;
        }
        try {
            sender.send(construire(n));
        } catch (MailException e) {
            // Pas d'adresse e-mail dans le journal : donnee personnelle.
            log.warn("Echec de l'envoi de la notification pour {} : {}", n.reference(), e.getMessage());
        }
    }

    SimpleMailMessage construire(NotificationCitoyen n) {
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(expediteur);
        m.setTo(n.email());
        String salutation = (n.nom() == null || n.nom().isBlank()) ? "Bonjour," : "Bonjour " + n.nom() + ",";
        // La reference contient un "/" (001/2026) : on l'encode dans le lien.
        String lienSuivi = urlSite + "/suivi?reference=" + URLEncoder.encode(n.reference(), StandardCharsets.UTF_8);
        StringBuilder corps = new StringBuilder(salutation).append("\n\n");
        if (n.type() == NotificationCitoyen.Type.RECU) {
            m.setSubject("SN Security - Signalement " + n.reference() + " re\u00e7u");
            corps.append("Votre signalement « ").append(n.titre()).append(" » a bien été reçu par la mairie de ")
                 .append(commune).append(".\n\n")
                 .append("Votre référence : ").append(n.reference()).append("\n");
        } else {
            m.setSubject("SN Security - Signalement " + n.reference() + " : " + n.statut());
            corps.append("Le statut de votre signalement « ").append(n.titre()).append(" » (")
                 .append(n.reference()).append(") est maintenant : ").append(n.statut()).append(".\n");
            if (n.reponse() != null && !n.reponse().isBlank()) {
                corps.append("\nRéponse de la mairie de ").append(commune).append(" :\n").append(n.reponse()).append("\n");
            }
        }
        corps.append("\nSuivre votre signalement : ").append(lienSuivi).append("\n\n")
             .append("Ceci est un message automatique, merci de ne pas y répondre.\n")
             .append("SN Security");
        m.setText(corps.toString());
        return m;
    }
}
