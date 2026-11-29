package com.snsecurity.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// Commune servie par la plateforme. Chaque signalement, categorie et compte
// du back-office (admin ou agent) appartient a une commune ; seul le
// super-administrateur n'en a pas et voit l'ensemble.
// Une commune desactivee ne recoit plus de signalements et ses comptes
// (admin, agents) ne peuvent plus se connecter ; ses donnees sont conservees.
@Entity
@Table(name = "communes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Commune {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String nom;

    // Code court et stable (ex : "THIAROYE-SUR-MER"), en majuscules.
    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Builder.Default
    @Column(nullable = false)
    private boolean actif = true;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @PrePersist
    protected void avantPersist() {
        if (this.dateCreation == null) {
            this.dateCreation = LocalDateTime.now();
        }
    }
}
