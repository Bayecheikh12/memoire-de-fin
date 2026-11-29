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

@Entity
@Table(name = "fichiers_preuve")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class FichierPreuve {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    // Nom du fichier tel qu'envoye par le navigateur : usage AFFICHAGE
    // UNIQUEMENT. Ne jamais l'utiliser pour construire un chemin disque
    // (c'est un vecteur classique de path traversal, ex: "../../etc/passwd").
    @Column(nullable = false, length = 255)
    private String nomOriginal;

    // Nom reellement utilise sur le disque : un UUID genere par le
    // FileStorageService, sans rapport avec le nom fourni par l'utilisateur.
    @Column(nullable = false, unique = true, length = 100)
    private String nomStocke;

    @Column(nullable = false, length = 100)
    private String typeMime;

    @Column(nullable = false)
    private long taille;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "signalement_id", nullable = false)
    private Signalement signalement;

    @Column(nullable = false, updatable = false)
    private LocalDateTime dateUpload;

    @PrePersist
    protected void avantPersist() {
        this.dateUpload = LocalDateTime.now();
    }
}
