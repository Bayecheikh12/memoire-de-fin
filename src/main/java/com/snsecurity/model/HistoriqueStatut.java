package com.snsecurity.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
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

// Une ligne par changement de statut d'un signalement (journal en ajout
// seul : jamais modifie ni supprime). L'auteur est le nom affiche du compte
// au moment du changement : il reste lisible meme si le compte change ensuite.
// Il n'est montre qu'au back-office, jamais sur le suivi citoyen.
@Entity
@Table(name = "historique_statuts",
        indexes = @Index(name = "idx_historique_signalement", columnList = "signalement_id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class HistoriqueStatut {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "signalement_id", nullable = false)
    private Signalement signalement;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private StatutSignalement ancienStatut;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutSignalement nouveauStatut;

    @Column(name = "date_changement", nullable = false, updatable = false)
    private LocalDateTime date;

    @Column(length = 150)
    private String auteur;

    @PrePersist
    protected void avantPersist() {
        if (this.date == null) {
            this.date = LocalDateTime.now();
        }
    }
}
