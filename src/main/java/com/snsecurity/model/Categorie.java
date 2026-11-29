package com.snsecurity.model;

import jakarta.persistence.Column;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
// Le nom est unique PAR commune : chaque commune a sa propre "Autre",
// "Insalubrite"... (CommuneMigration retire l'ancienne contrainte globale).
@Table(name = "categories", uniqueConstraints = @UniqueConstraint(name = "uk_categorie_commune_nom",
        columnNames = {"commune_id", "nom"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Categorie {

    // Categorie "fourre-tout" creee au demarrage par DataInitializer. Elle est
    // reperee par son nom : toujours en dernier dans les listes, et le citoyen
    // doit preciser le type de probleme quand il la choisit.
    public static final String NOM_AUTRE = "Autre";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @Column(nullable = false, length = 100)
    private String nom;

    // Colonne nullable en base uniquement pour que ddl-auto=update puisse
    // l'ajouter a une table deja remplie ; CommuneMigration rattache les
    // lignes existantes et les services renseignent toujours la commune.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "commune_id")
    private Commune commune;

    @Column(length = 255)
    private String description;

    // Classe d'icone Bootstrap Icons (ex: "bi-trash") affichee sur l'accueil
    @Builder.Default
    @Column(length = 50)
    private String icone = "bi-exclamation-circle";

    public boolean isAutre() {
        return NOM_AUTRE.equalsIgnoreCase(nom);
    }

    // Pas de @OneToMany vers Signalement ici : pour compter les signalements
    // par categorie (page d'accueil), on passe par une requete d'agregation
    // du repository plutot que de charger une collection paresseuse.
}
