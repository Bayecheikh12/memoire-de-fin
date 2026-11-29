package com.snsecurity.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "signalements")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Signalement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    // Reference publique au format "numero d'ordre/annee" (ex : 001/2026),
    // calculee par SignalementService avant l'enregistrement. La contrainte
    // unique garantit qu'un meme numero ne peut jamais etre donne deux fois.
    @Column(unique = true, length = 20)
    private String reference;

    @Column(nullable = false, length = 150)
    private String titre;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 255)
    private String localisation;

    // Position GPS choisie sur la carte du formulaire. Facultative : le
    // citoyen peut se contenter de decrire le lieu en texte.
    private Double latitude;

    private Double longitude;

    // Commune destinataire, deduite de la categorie choisie. Nullable en
    // base pour la meme raison que Categorie.commune (migration a chaud).
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "commune_id")
    private Commune commune;

    // Compte du citoyen qui a depose le signalement (null sans compte). Sert
    // uniquement a "Mes signalements" : jamais affiche au back-office, pour
    // qu'un signalement anonyme le reste meme quand il vient d'un compte.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "citoyen_id")
    private Citoyen citoyen;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categorie_id", nullable = false)
    private Categorie categorie;

    // Renseignee uniquement pour la categorie "Autre" : le citoyen y precise
    // le type de probleme (verifie par SignalementController et SignalementService).
    @Column(length = 100)
    private String precisionCategorie;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    @Column(nullable = false, length = 20)
    private StatutSignalement statut = StatutSignalement.NOUVEAU;

    // Agent responsable du traitement (null tant que personne n'est assigne)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "agent_assigne_id")
    private UtilisateurAdmin agentAssigne;

    @Builder.Default
    @Column(nullable = false)
    private boolean anonyme = false;

    // Renseignes uniquement si anonyme = false (verifie au niveau service/DTO,
    // pas ici : l'entite ne fait pas de logique metier).
    @Column(length = 100)
    private String nomDeclarant;

    @Column(length = 150)
    private String emailDeclarant;

    @Column(length = 20)
    private String telephoneDeclarant;

    @Column(columnDefinition = "TEXT")
    private String reponseAdmin;

    @Builder.Default
    @OneToMany(mappedBy = "signalement", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    private List<FichierPreuve> fichiers = new ArrayList<>();

    @Column(nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @Column(nullable = false)
    private LocalDateTime dateMiseAJour;

    // Posee quand le statut passe a RESOLU : sert au calcul du delai moyen
    // de traitement affiche dans les statistiques.
    private LocalDateTime dateResolution;

    @PrePersist
    protected void avantPersist() {
        LocalDateTime maintenant = LocalDateTime.now();
        // Une date deja renseignee est conservee : seul le jeu de donnees de
        // demonstration s'en sert, pour repartir les signalements dans le temps.
        if (this.dateCreation == null) {
            this.dateCreation = maintenant;
        }
        this.dateMiseAJour = maintenant;
    }

    @PreUpdate
    protected void avantUpdate() {
        this.dateMiseAJour = LocalDateTime.now();
    }

    public void ajouterFichier(FichierPreuve fichier) {
        fichiers.add(fichier);
        fichier.setSignalement(this);
    }

    // Libelle de categorie a afficher : "Autre : <precision>" pour la
    // categorie Autre, sinon le nom de la categorie.
    public String getCategorieAffichee() {
        if (categorie == null) {
            return "";
        }
        if (categorie.isAutre() && precisionCategorie != null && !precisionCategorie.isBlank()) {
            return categorie.getNom() + " : " + precisionCategorie;
        }
        return categorie.getNom();
    }

    public boolean isGeolocalise() {
        return latitude != null && longitude != null;
    }

    // Delai de traitement d'une plainte fixe par le manuel PACASEN (MGR/P/G).
    public static final int DELAI_TRAITEMENT_JOURS = 21;

    public boolean isCloture() {
        return statut == StatutSignalement.RESOLU || statut == StatutSignalement.REJETE;
    }

    public LocalDateTime getDateEcheance() {
        return dateCreation == null ? null : dateCreation.plusDays(DELAI_TRAITEMENT_JOURS);
    }

    // Dossier encore ouvert alors que le delai de 21 jours est depasse.
    public boolean isEnRetard() {
        return !isCloture() && dateCreation != null && LocalDateTime.now().isAfter(getDateEcheance());
    }
}
