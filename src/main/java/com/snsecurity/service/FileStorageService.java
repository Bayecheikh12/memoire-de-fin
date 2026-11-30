package com.snsecurity.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.snsecurity.exception.FileStorageException;
import com.snsecurity.model.FichierPreuve;

@Service
public class FileStorageService {

    private static final long TAILLE_MAX_OCTETS = 10L * 1024 * 1024; // 10 Mo

    // Double controle (type MIME declare ET extension) : un fichier doit
    // passer les deux pour etre accepte. Ca bloque a la fois un fichier
    // renomme avec une fausse extension et un Content-Type usurpe.
    private static final Set<String> TYPES_MIME_AUTORISES = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/webp", "application/pdf");
    private static final Set<String> EXTENSIONS_AUTORISEES = Set.of(
            "jpg", "jpeg", "png", "gif", "webp", "pdf");

    private final Path racineStockage;

    public FileStorageService(@Value("${app.upload.dir}") String dossierUpload) {
        this.racineStockage = Paths.get(dossierUpload).toAbsolutePath().normalize();
        try {
            Files.createDirectories(racineStockage);
        } catch (IOException e) {
            throw new FileStorageException("Impossible de creer le dossier de stockage des fichiers", e);
        }
    }

    public List<FichierPreuve> stocker(List<MultipartFile> fichiers) {
        if (fichiers == null) {
            return List.of();
        }
        List<FichierPreuve> resultat = new ArrayList<>();
        for (MultipartFile fichier : fichiers) {
            if (fichier != null && !fichier.isEmpty()) {
                resultat.add(stockerUnFichier(fichier));
            }
        }
        return resultat;
    }

    // Lecture d'une preuve deja enregistree. nomStocke vient de la base
    // (jamais directement de l'URL : PieceJointeController le retrouve d'abord
    // en base) ; on verifie quand meme que le chemin reste dans le dossier.
    public org.springframework.core.io.Resource charger(String nomStocke) {
        Path chemin = racineStockage.resolve(nomStocke).normalize();
        if (!chemin.startsWith(racineStockage) || !Files.isReadable(chemin)) {
            throw new com.snsecurity.exception.ResourceNotFoundException("Fichier introuvable");
        }
        return new org.springframework.core.io.FileSystemResource(chemin);
    }

    private FichierPreuve stockerUnFichier(MultipartFile fichier) {
        validerTypeEtTaille(fichier);

        // StringUtils.cleanPath neutralise les sequences comme "../" avant
        // meme qu'on regarde le contenu : nomOriginal ne sert qu'a l'affichage,
        // mais on le nettoie quand meme par precaution.
        String nomOriginal = StringUtils.cleanPath(
                Objects.requireNonNullElse(fichier.getOriginalFilename(), "fichier"));
        if (nomOriginal.contains("..")) {
            throw new FileStorageException("Nom de fichier invalide : " + nomOriginal);
        }

        String extension = extraireExtensionValidee(nomOriginal);
        String nomStocke = UUID.randomUUID() + "." + extension;

        Path cible = racineStockage.resolve(nomStocke).normalize();
        if (!cible.getParent().equals(racineStockage)) {
            // En pratique inatteignable ici (nomStocke est un UUID genere par
            // nous), mais on garde cette verification de canonicalisation :
            // c'est la derniere ligne de defense standard contre le path
            // traversal, utile si ce code evolue un jour.
            throw new FileStorageException("Chemin de destination invalide");
        }

        try {
            Files.copy(fichier.getInputStream(), cible, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new FileStorageException("Echec de l'enregistrement du fichier " + nomOriginal, e);
        }

        return FichierPreuve.builder()
                .nomOriginal(nomOriginal)
                .nomStocke(nomStocke)
                .typeMime(fichier.getContentType())
                .taille(fichier.getSize())
                .build();
    }

    private void validerTypeEtTaille(MultipartFile fichier) {
        if (fichier.getSize() > TAILLE_MAX_OCTETS) {
            throw new FileStorageException("Le fichier " + fichier.getOriginalFilename() + " depasse 10 Mo");
        }
        String typeMime = fichier.getContentType();
        if (typeMime == null || !TYPES_MIME_AUTORISES.contains(typeMime.toLowerCase())) {
            throw new FileStorageException("Type de fichier non autorise : " + typeMime);
        }
    }

    private String extraireExtensionValidee(String nomFichier) {
        int pointIndex = nomFichier.lastIndexOf('.');
        String extension = (pointIndex >= 0 && pointIndex < nomFichier.length() - 1)
                ? nomFichier.substring(pointIndex + 1).toLowerCase()
                : "";
        if (!EXTENSIONS_AUTORISEES.contains(extension)) {
            throw new FileStorageException("Extension de fichier non autorisee : " + extension);
        }
        return extension;
    }
}
