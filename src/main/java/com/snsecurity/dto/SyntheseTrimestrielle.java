package com.snsecurity.dto;

import java.time.LocalDate;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Getter;

// Synthese trimestrielle des plaintes, sur le modele demande par le manuel
// PACASEN (mecanisme MGR/P/G) : nombre de plaintes recues, traitees,
// non fondees, encore ouvertes et en retard, par categorie.
@Getter
@AllArgsConstructor
public class SyntheseTrimestrielle {

    private final int annee;
    private final int trimestre;
    private final LocalDate debut;
    private final LocalDate fin;
    private final long recus;
    private final long resolus;
    private final long nonFondes;
    private final long ouverts;
    private final long enRetard;
    // Dossiers clotures en 21 jours au plus
    private final long cloturesDansLeDelai;
    // null si aucun dossier n'a ete cloture
    private final Double delaiMoyenJours;
    private final List<Ligne> parCategorie;

    public long getClotures() {
        return resolus + nonFondes;
    }

    public int getTauxTraitement() {
        return recus == 0 ? 0 : (int) Math.round(100.0 * getClotures() / recus);
    }

    public int getTauxDansLeDelai() {
        return getClotures() == 0 ? 0 : (int) Math.round(100.0 * cloturesDansLeDelai / getClotures());
    }

    public record Ligne(String categorie, long recus, long resolus, long nonFondes, long ouverts, long enRetard) {
    }
}
