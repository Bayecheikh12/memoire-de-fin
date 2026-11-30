package com.snsecurity.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

// Centralise la traduction des exceptions en pages d'erreur. But securite :
// aucun message technique (requete SQL, chemin disque, stack trace) ne doit
// jamais atteindre l'utilisateur final, citoyen ou admin.
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String ressourceIntrouvable(ResourceNotFoundException ex, Model model) {
        model.addAttribute("statusCode", HttpStatus.NOT_FOUND.value());
        model.addAttribute("message", ex.getMessage());
        return "erreur";
    }

    // URL inconnue (page ou fichier statique) : un vrai 404, et non une
    // "erreur inattendue" 500 journalisee comme un incident.
    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String pageIntrouvable(NoResourceFoundException ex, Model model) {
        model.addAttribute("statusCode", HttpStatus.NOT_FOUND.value());
        model.addAttribute("message", "La page demandee n'existe pas.");
        return "erreur";
    }

    @ExceptionHandler(AccesRefuseException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public String accesRefuse(AccesRefuseException ex, Model model) {
        log.warn("Acces refuse : {}", ex.getMessage());
        model.addAttribute("statusCode", HttpStatus.FORBIDDEN.value());
        model.addAttribute("message", ex.getMessage());
        return "erreur";
    }

    @ExceptionHandler(RegleMetierException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String regleMetier(RegleMetierException ex, Model model) {
        model.addAttribute("statusCode", HttpStatus.BAD_REQUEST.value());
        model.addAttribute("message", ex.getMessage());
        return "erreur";
    }

    @ExceptionHandler(FileStorageException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String erreurFichier(FileStorageException ex, Model model) {
        log.warn("Erreur de stockage de fichier : {}", ex.getMessage());
        model.addAttribute("statusCode", HttpStatus.BAD_REQUEST.value());
        model.addAttribute("message", "Le fichier envoye n'a pas pu etre traite. Verifiez son format et sa taille.");
        return "erreur";
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String fichierTropVolumineux(MaxUploadSizeExceededException ex, Model model) {
        model.addAttribute("statusCode", HttpStatus.BAD_REQUEST.value());
        model.addAttribute("message", "Un des fichiers depasse la taille maximale autorisee (10 Mo).");
        return "erreur";
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public String erreurInattendue(Exception ex, Model model) {
        log.error("Erreur inattendue", ex);
        model.addAttribute("statusCode", HttpStatus.INTERNAL_SERVER_ERROR.value());
        model.addAttribute("message", "Une erreur inattendue est survenue. Veuillez reessayer.");
        return "erreur";
    }
}
