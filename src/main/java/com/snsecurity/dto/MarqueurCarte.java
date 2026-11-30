package com.snsecurity.dto;

// Donnees minimales envoyees a la carte du back-office (JSON) : jamais de
// coordonnees du declarant, uniquement ce qu'il faut pour placer et
// identifier le signalement.
public record MarqueurCarte(
        Long id,
        String reference,
        String titre,
        String categorie,
        String statut,
        String statutLibelle,
        String couleur,
        double latitude,
        double longitude) {
}
