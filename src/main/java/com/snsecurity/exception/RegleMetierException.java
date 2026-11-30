package com.snsecurity.exception;

// Violation d'une regle de gestion (nom de categorie deja pris, categorie
// encore utilisee...). Le message est redige pour etre affiche tel quel.
public class RegleMetierException extends RuntimeException {

    public RegleMetierException(String message) {
        super(message);
    }
}
