package com.snsecurity.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// Compte citoyen, obligatoire pour deposer un signalement. Il permet de
// retrouver ses signalements dans "Mes signalements". Le citoyen se connecte
// avec son numero de telephone ou son e-mail. Pas de @ToString : le hash ne
// doit jamais finir dans un log.
@Entity
@Table(name = "citoyens")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Citoyen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @Column(nullable = false, length = 100)
    private String nom;

    @Column(nullable = false, length = 100)
    private String prenom;

    // Chiffres uniquement (normalise par CitoyenService) : sert d'identifiant
    // de connexion et de nom d'utilisateur Spring Security.
    @Column(nullable = false, unique = true, length = 20)
    private String telephone;

    @Column(unique = true, length = 150)
    private String email;

    // Hash BCrypt, jamais le mot de passe en clair.
    @Column(nullable = false, length = 100)
    private String motDePasse;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "commune_id", nullable = false)
    private Commune commune;

    @Builder.Default
    @Column(nullable = false)
    private boolean actif = true;

    // Colonne "date_creation" conservee (deja presente en base) : seul le nom
    // Java change, aucune migration n'est necessaire.
    @Column(name = "date_creation", nullable = false, updatable = false)
    private LocalDateTime dateInscription;

    // Date a laquelle le citoyen a coche la case de consentement au
    // traitement de ses donnees (preuve du consentement). Null pour les
    // comptes crees avant l'ajout de la case.
    private LocalDateTime dateConsentement;

    @PrePersist
    protected void avantPersist() {
        if (this.dateInscription == null) {
            this.dateInscription = LocalDateTime.now();
        }
    }

    public String getNomComplet() {
        return prenom + " " + nom;
    }
}
