package com.snsecurity.service;

import java.util.Set;

import com.snsecurity.model.Signalement;

// Ce que l'utilisateur connecte a le droit de voir dans le back-office.
// - communeId : commune a laquelle les donnees sont limitees (null = toutes
//   les communes : super-administrateur ou chiffres publics globaux).
// - toutVoir = true : administrateur, aucune restriction dans sa commune.
// - sinon : agent, limite a ses categories + aux signalements qui lui sont
//   assignes + aux signalements "Autre" que personne n'a encore pris en
//   charge (sinon ils ne seraient vus par aucun agent).
public record Perimetre(Long communeId, boolean toutVoir, Long utilisateurId, Set<Long> categorieIds,
                        Long categorieAutreId) {

    // Toutes les communes, sans restriction.
    public static Perimetre global() {
        return new Perimetre(null, true, null, Set.of(), null);
    }

    // Administrateur d'une commune : tout ce qui concerne sa commune.
    public static Perimetre commune(Long communeId) {
        return new Perimetre(communeId, true, null, Set.of(), null);
    }

    public static Perimetre agent(Long utilisateurId, Set<Long> categorieIds) {
        return agent(null, utilisateurId, categorieIds, null);
    }

    public static Perimetre agent(Long utilisateurId, Set<Long> categorieIds, Long categorieAutreId) {
        return agent(null, utilisateurId, categorieIds, categorieAutreId);
    }

    public static Perimetre agent(Long communeId, Long utilisateurId, Set<Long> categorieIds, Long categorieAutreId) {
        return new Perimetre(communeId, false, utilisateurId, Set.copyOf(categorieIds), categorieAutreId);
    }

    // Meme regle que SignalementSpecifications.selon, appliquee a un
    // signalement deja charge (detail, changement de statut...).
    public boolean couvre(Signalement signalement) {
        if (communeId != null && (signalement.getCommune() == null
                || !communeId.equals(signalement.getCommune().getId()))) {
            return false;
        }
        if (toutVoir) {
            return true;
        }
        boolean assigneAMoi = signalement.getAgentAssigne() != null
                && utilisateurId.equals(signalement.getAgentAssigne().getId());
        Long categorieId = signalement.getCategorie().getId();
        boolean autreNonAssigne = categorieAutreId != null && categorieAutreId.equals(categorieId)
                && signalement.getAgentAssigne() == null;
        return assigneAMoi || categorieIds.contains(categorieId) || autreNonAssigne;
    }
}
