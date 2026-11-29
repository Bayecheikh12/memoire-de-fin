package com.snsecurity.model;

// Libelle, icone et couleur sont centralises ici pour que badges, graphiques
// et marqueurs de carte affichent toujours la meme chose pour un statut.
// RESOLU et REJETE cloturent le dossier : plainte fondee et traitee, ou
// plainte non fondee (vocabulaire du manuel PACASEN, mecanisme MGR/P/G).
public enum StatutSignalement {
    NOUVEAU("Nouveau", "bi-inbox", "#2a78d6"),
    EN_COURS("En cours", "bi-hourglass-split", "#eda100"),
    RESOLU("Résolu", "bi-check-circle", "#1baf7a"),
    REJETE("Non fondé", "bi-x-circle", "#e34948");

    private final String libelle;
    private final String icone;
    private final String couleur;

    StatutSignalement(String libelle, String icone, String couleur) {
        this.libelle = libelle;
        this.icone = icone;
        this.couleur = couleur;
    }

    public String getLibelle() {
        return libelle;
    }

    public String getIcone() {
        return icone;
    }

    public String getCouleur() {
        return couleur;
    }
}
