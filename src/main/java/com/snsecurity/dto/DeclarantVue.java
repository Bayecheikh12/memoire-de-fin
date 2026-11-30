package com.snsecurity.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

// Ce que le back-office (agents, administrateurs) a le droit de voir du
// declarant d'un signalement. Construit par SignalementService.declarant :
// pour un signalement anonyme, nom, telephone et e-mail sont TOUJOURS null,
// quel que soit le contenu de l'entite ou le compte citoyen lie. Les vues
// du back-office n'affichent que cet objet, jamais les champs de l'entite.
@Getter
@AllArgsConstructor
public class DeclarantVue {

    public static final String LIBELLE_ANONYME = "Citoyen anonyme";

    private final boolean anonyme;
    private final String nom;
    private final String telephone;
    private final String email;

    public static DeclarantVue anonyme() {
        return new DeclarantVue(true, null, null, null);
    }

    // Nom a afficher : "Citoyen anonyme" si le citoyen l'a demande.
    public String getLibelle() {
        if (anonyme) {
            return LIBELLE_ANONYME;
        }
        return nom != null && !nom.isBlank() ? nom : "Non renseigné";
    }
}
