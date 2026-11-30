package com.snsecurity.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.snsecurity.dto.SyntheseTrimestrielle;
import com.snsecurity.exception.RegleMetierException;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.StatutSignalement;
import com.snsecurity.repository.SignalementRepository;

import lombok.RequiredArgsConstructor;

// Calcule la synthese trimestrielle des plaintes recues par la mairie.
// Les plaintes sont rattachees au trimestre de leur date de reception.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SyntheseService {

    private final SignalementRepository signalementRepository;

    public SyntheseTrimestrielle calculer(int annee, int trimestre) {
        return calculer(annee, trimestre, null);
    }

    // communeId : commune de l'administrateur (null = toutes les communes).
    public SyntheseTrimestrielle calculer(int annee, int trimestre, Long communeId) {
        if (trimestre < 1 || trimestre > 4) {
            throw new RegleMetierException("Le trimestre doit etre compris entre 1 et 4.");
        }
        LocalDate debut = LocalDate.of(annee, (trimestre - 1) * 3 + 1, 1);
        LocalDate finExclue = debut.plusMonths(3);
        List<Signalement> signalements = communeId == null
                ? signalementRepository.findByDateCreationGreaterThanEqualAndDateCreationLessThan(
                        debut.atStartOfDay(), finExclue.atStartOfDay())
                : signalementRepository.findByCommuneIdAndDateCreationGreaterThanEqualAndDateCreationLessThan(
                        communeId, debut.atStartOfDay(), finExclue.atStartOfDay());

        long resolus = 0, nonFondes = 0, ouverts = 0, enRetard = 0, dansLeDelai = 0, heuresCloture = 0, nbDelais = 0;
        Map<String, long[]> parCategorie = new TreeMap<>();
        for (Signalement s : signalements) {
            long[] ligne = parCategorie.computeIfAbsent(s.getCategorieAffichee(), k -> new long[5]);
            ligne[0]++;
            if (s.getStatut() == StatutSignalement.RESOLU) {
                resolus++;
                ligne[1]++;
            } else if (s.getStatut() == StatutSignalement.REJETE) {
                nonFondes++;
                ligne[2]++;
            } else {
                ouverts++;
                ligne[3]++;
            }
            if (s.isEnRetard()) {
                enRetard++;
                ligne[4]++;
            }
            LocalDateTime finTraitement = s.getStatut() == StatutSignalement.RESOLU ? s.getDateResolution()
                    : s.getStatut() == StatutSignalement.REJETE ? s.getDateMiseAJour() : null;
            if (finTraitement != null) {
                long heures = Duration.between(s.getDateCreation(), finTraitement).toHours();
                heuresCloture += heures;
                nbDelais++;
                if (heures <= Signalement.DELAI_TRAITEMENT_JOURS * 24L) {
                    dansLeDelai++;
                }
            }
        }
        List<SyntheseTrimestrielle.Ligne> lignes = new ArrayList<>();
        parCategorie.forEach((nom, l) -> lignes.add(new SyntheseTrimestrielle.Ligne(nom, l[0], l[1], l[2], l[3], l[4])));
        Double delaiMoyen = nbDelais == 0 ? null : Math.round(heuresCloture / (double) nbDelais / 24.0 * 10) / 10.0;
        return new SyntheseTrimestrielle(annee, trimestre, debut, finExclue.minusDays(1), signalements.size(),
                resolus, nonFondes, ouverts, enRetard, dansLeDelai, delaiMoyen, lignes);
    }
}
