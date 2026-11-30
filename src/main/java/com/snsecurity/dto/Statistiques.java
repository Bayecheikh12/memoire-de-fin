package com.snsecurity.dto;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.snsecurity.model.StatutSignalement;

import lombok.AllArgsConstructor;
import lombok.Getter;

// Indicateurs du tableau de bord, deja agreges par StatistiqueService.
// Classe a getters (et non record) pour rester lisible depuis Thymeleaf.
@Getter
@AllArgsConstructor
public class Statistiques {

    private final long total;
    private final Map<StatutSignalement, Long> parStatut;
    // Nom de categorie -> nombre, trie du plus grand au plus petit
    private final Map<String, Long> parCategorie;
    private final List<String> moisLabels;
    private final List<Long> moisValeurs;
    // null si aucun signalement n'a encore ete resolu
    private final Double delaiMoyenJours;
    private final long nonAssignes;
    // Dossiers ouverts depuis plus de 21 jours (delai du manuel PACASEN)
    private final long enRetard;

    public long nombre(StatutSignalement statut) {
        return parStatut.getOrDefault(statut, 0L);
    }

    // Part des signalements resolus, en pourcentage du total.
    public int getTauxResolution() {
        return total == 0 ? 0 : (int) Math.round(100.0 * nombre(StatutSignalement.RESOLU) / total);
    }

    public long getNouveaux() {
        return nombre(StatutSignalement.NOUVEAU);
    }

    public long getResolus() {
        return nombre(StatutSignalement.RESOLU);
    }

    public long getEnAttente() {
        return nombre(StatutSignalement.NOUVEAU) + nombre(StatutSignalement.EN_COURS);
    }

    // Donnees pretes a l'emploi pour Chart.js (serialisees en JSON par Thymeleaf)
    public Map<String, Object> getGraphiques() {
        List<StatutSignalement> statuts = Arrays.asList(StatutSignalement.values());
        return Map.of(
                "mois", Map.of("labels", moisLabels, "valeurs", moisValeurs),
                "statuts", Map.of(
                        "labels", statuts.stream().map(StatutSignalement::getLibelle).toList(),
                        "valeurs", statuts.stream().map(this::nombre).toList(),
                        "couleurs", statuts.stream().map(StatutSignalement::getCouleur).toList()),
                "categories", Map.of(
                        "labels", List.copyOf(parCategorie.keySet()),
                        "valeurs", List.copyOf(parCategorie.values())));
    }
}
