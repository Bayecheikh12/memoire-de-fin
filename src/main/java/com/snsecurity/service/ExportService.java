package com.snsecurity.service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.stereotype.Service;

import com.snsecurity.model.Signalement;

// Export CSV lisible directement par Excel (separateur ";" et BOM UTF-8 pour
// les accents). Les coordonnees des declarants ne sont volontairement PAS
// exportees : un fichier sorti de l'application echappe a tout controle d'acces.
@Service
public class ExportService {

    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String BOM = "﻿";

    public byte[] versCsv(List<Signalement> signalements) {
        StringBuilder csv = new StringBuilder(BOM);
        ligne(csv, "Reference", "Titre", "Categorie", "Statut", "Localisation",
                "Latitude", "Longitude", "Agent assigne", "Anonyme", "Date de creation", "Date de resolution");
        for (Signalement s : signalements) {
            ligne(csv,
                    s.getReference(),
                    s.getTitre(),
                    s.getCategorieAffichee(),
                    s.getStatut().getLibelle(),
                    s.getLocalisation(),
                    s.getLatitude() == null ? "" : s.getLatitude().toString(),
                    s.getLongitude() == null ? "" : s.getLongitude().toString(),
                    s.getAgentAssigne() == null ? "" : s.getAgentAssigne().getNomAffiche(),
                    s.isAnonyme() ? "Oui" : "Non",
                    date(s.getDateCreation()),
                    date(s.getDateResolution()));
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private void ligne(StringBuilder csv, String... valeurs) {
        for (int i = 0; i < valeurs.length; i++) {
            if (i > 0) {
                csv.append(';');
            }
            csv.append(echapper(valeurs[i]));
        }
        csv.append("\r\n");
    }

    // Guillemets doubles autour de chaque valeur (gere ; et retours a la ligne).
    // Un prefixe ' neutralise les valeurs commencant par = + - @ : sans lui,
    // Excel les executerait comme des formules (injection CSV).
    private String echapper(String valeur) {
        if (valeur == null) {
            return "\"\"";
        }
        String nettoyee = valeur;
        if (!nettoyee.isEmpty() && "=+-@".indexOf(nettoyee.charAt(0)) >= 0) {
            nettoyee = "'" + nettoyee;
        }
        return "\"" + nettoyee.replace("\"", "\"\"") + "\"";
    }

    private String date(LocalDateTime date) {
        return date == null ? "" : FORMAT_DATE.format(date);
    }
}
