package com.snsecurity.repository;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import com.snsecurity.dto.FiltreSignalement;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.service.Perimetre;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

public final class SignalementSpecifications {

    private SignalementSpecifications() {
    }

    // Combine le perimetre de l'utilisateur connecte (ce qu'il a le droit de
    // voir) et les filtres saisis (ce qu'il veut voir). Le perimetre est
    // applique a chaque requete : liste, export, carte et statistiques.
    public static Specification<Signalement> selon(FiltreSignalement filtre, Perimetre perimetre) {
        return (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();

            // Cloisonnement par commune : un admin ou un agent ne voit jamais
            // les signalements d'une autre commune. communeId null = toutes
            // les communes (super-administrateur, chiffres publics).
            if (perimetre.communeId() != null) {
                conditions.add(cb.equal(root.get("commune").get("id"), perimetre.communeId()));
            }

            if (!perimetre.toutVoir()) {
                // Jointure externe : un signalement sans agent assigne doit
                // rester visible s'il est dans une categorie de l'agent.
                Join<Signalement, UtilisateurAdmin> agent = root.join("agentAssigne", JoinType.LEFT);
                List<Predicate> visibles = new ArrayList<>();
                visibles.add(cb.equal(agent.get("id"), perimetre.utilisateurId()));
                if (!perimetre.categorieIds().isEmpty()) {
                    visibles.add(root.get("categorie").get("id").in(perimetre.categorieIds()));
                }
                // Les signalements "Autre" non assignes sont visibles de tous
                // les agents, pour que personne ne les rate.
                if (perimetre.categorieAutreId() != null) {
                    visibles.add(cb.and(
                            cb.equal(root.get("categorie").get("id"), perimetre.categorieAutreId()),
                            cb.isNull(root.get("agentAssigne"))));
                }
                conditions.add(cb.or(visibles.toArray(new Predicate[0])));
            }

            if (filtre != null) {
                if (filtre.getStatut() != null) {
                    conditions.add(cb.equal(root.get("statut"), filtre.getStatut()));
                }
                if (filtre.getCategorieId() != null) {
                    conditions.add(cb.equal(root.get("categorie").get("id"), filtre.getCategorieId()));
                }
                if (StringUtils.hasText(filtre.getMotCle())) {
                    String motif = "%" + filtre.getMotCle().trim().toLowerCase() + "%";
                    conditions.add(cb.or(
                            cb.like(cb.lower(root.get("titre")), motif),
                            cb.like(cb.lower(root.get("reference")), motif),
                            cb.like(cb.lower(root.get("localisation")), motif)));
                }
            }

            return cb.and(conditions.toArray(new Predicate[0]));
        };
    }
}
