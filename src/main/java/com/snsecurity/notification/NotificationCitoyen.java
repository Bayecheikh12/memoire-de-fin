package com.snsecurity.notification;

// Message a envoyer au citoyen. Ne contient que des chaines deja lues
// pendant la transaction : l'envoi a lieu apres le commit, sans acces
// aux entites JPA (chargement paresseux impossible a ce moment-la).
public record NotificationCitoyen(
        Type type,
        String email,
        String nom,
        String reference,
        String titre,
        String statut,
        String reponse) {

    public enum Type { RECU, STATUT_CHANGE }
}
