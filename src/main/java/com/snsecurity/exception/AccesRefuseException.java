package com.snsecurity.exception;

// Levee quand un agent tente d'ouvrir ou de modifier un signalement hors de
// son perimetre (categorie non attribuee, et signalement non assigne a lui).
public class AccesRefuseException extends RuntimeException {

    public AccesRefuseException(String message) {
        super(message);
    }
}
