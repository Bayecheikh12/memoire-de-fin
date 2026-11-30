package com.snsecurity.dto;

import com.snsecurity.model.StatutSignalement;

import lombok.Getter;
import lombok.Setter;

// Criteres de recherche du back-office (liste, export CSV, carte). Tous
// facultatifs : un critere null est simplement ignore.
@Getter
@Setter
public class FiltreSignalement {

    private StatutSignalement statut;
    private Long categorieId;
    private String motCle;
}
