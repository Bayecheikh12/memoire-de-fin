package com.snsecurity.controller;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.snsecurity.exception.AccesRefuseException;
import com.snsecurity.exception.ResourceNotFoundException;
import com.snsecurity.model.FichierPreuve;
import com.snsecurity.repository.FichierPreuveRepository;
import com.snsecurity.service.FileStorageService;
import com.snsecurity.service.PerimetreService;

import lombok.RequiredArgsConstructor;

// Remplace l'ancien ResourceHandler statique /uploads/** : une preuve n'est
// envoyee que si son signalement fait partie du perimetre (commune, et
// categories pour un agent) du compte connecte. Connaitre l'UUID du fichier
// ne suffit donc plus pour lire la preuve d'une autre commune.
@Controller
@RequiredArgsConstructor
public class PieceJointeController {

    private final FichierPreuveRepository fichierPreuveRepository;
    private final FileStorageService fileStorageService;
    private final PerimetreService perimetreService;

    @GetMapping("/uploads/{nomStocke:[A-Za-z0-9._-]+}")
    public ResponseEntity<org.springframework.core.io.Resource> telecharger(@PathVariable String nomStocke,
                                                                            Authentication authentication) {
        FichierPreuve fichier = fichierPreuveRepository.findByNomStocke(nomStocke)
                .orElseThrow(() -> new ResourceNotFoundException("Fichier introuvable"));
        if (!perimetreService.pour(authentication).couvre(fichier.getSignalement())) {
            throw new AccesRefuseException("Ce fichier ne fait pas partie de votre perimetre.");
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(fichier.getTypeMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(fichier.getNomOriginal(), java.nio.charset.StandardCharsets.UTF_8)
                                .build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(fileStorageService.charger(fichier.getNomStocke()));
    }
}
