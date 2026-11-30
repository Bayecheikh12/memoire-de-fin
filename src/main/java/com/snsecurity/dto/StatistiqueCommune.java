package com.snsecurity.dto;

import com.snsecurity.model.Commune;

import lombok.AllArgsConstructor;
import lombok.Getter;

// Une ligne du tableau "toutes communes" du super-administrateur.
// Classe a getters (et non record) pour rester lisible depuis Thymeleaf.
@Getter
@AllArgsConstructor
public class StatistiqueCommune {

    private final Commune commune;
    private final long total;
    private final long nouveaux;
    private final long enCours;
    private final long resolus;
    private final long nonFondes;
    private final long administrateurs;
    private final long agents;

    public int getTauxResolution() {
        return total == 0 ? 0 : (int) Math.round(100.0 * resolus / total);
    }
}
