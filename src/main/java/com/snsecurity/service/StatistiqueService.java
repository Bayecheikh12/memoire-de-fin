package com.snsecurity.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.snsecurity.dto.Statistiques;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.StatutSignalement;
import com.snsecurity.repository.SignalementSpecifications;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.RequiredArgsConstructor;

// Agregations du tableau de bord, calculees en base (GROUP BY) et non en
// chargeant tous les signalements. Le perimetre de l'utilisateur est
// reapplique via la meme Specification que la liste : un agent ne voit
// que les chiffres de ses propres categories.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StatistiqueService {

    private static final int NOMBRE_MOIS = 12;
    private static final DateTimeFormatter FORMAT_MOIS = DateTimeFormatter.ofPattern("MMM yy", Locale.FRENCH);

    private final EntityManager entityManager;

    public Statistiques calculer(Perimetre perimetre) {
        Specification<Signalement> spec = SignalementSpecifications.selon(null, perimetre);

        Map<StatutSignalement, Long> parStatut = new EnumMap<>(StatutSignalement.class);
        for (StatutSignalement statut : StatutSignalement.values()) {
            parStatut.put(statut, 0L);
        }
        parStatut.putAll(compterPar(spec, root -> root.get("statut")));

        Map<String, Long> parCategorie = new LinkedHashMap<>();
        this.<String>compterPar(spec, root -> root.join("categorie").get("nom")).entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .forEach(e -> parCategorie.put(e.getKey(), e.getValue()));

        long total = parStatut.values().stream().mapToLong(Long::longValue).sum();

        List<String> moisLabels = new ArrayList<>();
        List<Long> moisValeurs = new ArrayList<>();
        remplirEvolutionMensuelle(spec, moisLabels, moisValeurs);

        return new Statistiques(total, parStatut, parCategorie, moisLabels, moisValeurs,
                delaiMoyenResolutionJours(spec), compterNonAssignes(spec), compterEnRetard(spec));
    }

    // SELECT cle, COUNT(*) ... WHERE <perimetre> GROUP BY cle
    private <K> Map<K, Long> compterPar(Specification<Signalement> spec, Function<Root<Signalement>, Expression<K>> cle) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Signalement> root = query.from(Signalement.class);
        Expression<K> expression = cle.apply(root);
        query.multiselect(expression, cb.count(root));
        appliquer(spec, root, query, cb);
        query.groupBy(expression);

        Map<K, Long> resultat = new LinkedHashMap<>();
        for (Tuple ligne : entityManager.createQuery(query).getResultList()) {
            resultat.put(ligne.get(0, expression.getJavaType()), ligne.get(1, Long.class));
        }
        return resultat;
    }

    private void remplirEvolutionMensuelle(Specification<Signalement> spec, List<String> labels, List<Long> valeurs) {
        YearMonth moisCourant = YearMonth.now();
        YearMonth premierMois = moisCourant.minusMonths(NOMBRE_MOIS - 1L);

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<LocalDateTime> query = cb.createQuery(LocalDateTime.class);
        Root<Signalement> root = query.from(Signalement.class);
        query.select(root.get("dateCreation"));
        appliquer(spec, root, query, cb,
                cb.greaterThanOrEqualTo(root.get("dateCreation"), premierMois.atDay(1).atStartOfDay()));

        // Regroupement par mois en Java : les fonctions de date (date_trunc,
        // extract...) different d'un SGBD a l'autre (PostgreSQL vs H2 en test).
        Map<YearMonth, Long> parMois = new LinkedHashMap<>();
        for (YearMonth mois = premierMois; !mois.isAfter(moisCourant); mois = mois.plusMonths(1)) {
            parMois.put(mois, 0L);
        }
        for (LocalDateTime date : entityManager.createQuery(query).getResultList()) {
            parMois.computeIfPresent(YearMonth.from(date), (mois, n) -> n + 1);
        }
        parMois.forEach((mois, n) -> {
            labels.add(FORMAT_MOIS.format(mois));
            valeurs.add(n);
        });
    }

    private Double delaiMoyenResolutionJours(Specification<Signalement> spec) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Signalement> root = query.from(Signalement.class);
        query.multiselect(root.get("dateCreation"), root.get("dateResolution"));
        appliquer(spec, root, query, cb,
                cb.equal(root.get("statut"), StatutSignalement.RESOLU),
                cb.isNotNull(root.get("dateResolution")));

        List<Tuple> lignes = entityManager.createQuery(query).getResultList();
        if (lignes.isEmpty()) {
            return null;
        }
        double heuresMoyennes = lignes.stream()
                .mapToLong(l -> Duration.between(l.get(0, LocalDateTime.class), l.get(1, LocalDateTime.class)).toHours())
                .average()
                .orElse(0);
        return Math.round(heuresMoyennes / 24.0 * 10) / 10.0;
    }

    private long compterNonAssignes(Specification<Signalement> spec) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<Signalement> root = query.from(Signalement.class);
        query.select(cb.count(root));
        appliquer(spec, root, query, cb,
                cb.isNull(root.get("agentAssigne")),
                root.get("statut").in(StatutSignalement.NOUVEAU, StatutSignalement.EN_COURS));
        return entityManager.createQuery(query).getSingleResult();
    }

    private long compterEnRetard(Specification<Signalement> spec) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<Signalement> root = query.from(Signalement.class);
        query.select(cb.count(root));
        LocalDateTime limite = LocalDateTime.now().minusDays(Signalement.DELAI_TRAITEMENT_JOURS);
        appliquer(spec, root, query, cb,
                cb.lessThan(root.get("dateCreation"), limite),
                root.get("statut").in(StatutSignalement.NOUVEAU, StatutSignalement.EN_COURS));
        return entityManager.createQuery(query).getSingleResult();
    }

    private void appliquer(Specification<Signalement> spec, Root<Signalement> root, CriteriaQuery<?> query,
                           CriteriaBuilder cb, Predicate... conditionsSupplementaires) {
        List<Predicate> conditions = new ArrayList<>(List.of(conditionsSupplementaires));
        Predicate predicatPerimetre = spec.toPredicate(root, query, cb);
        if (predicatPerimetre != null) {
            conditions.add(predicatPerimetre);
        }
        query.where(conditions.toArray(new Predicate[0]));
    }
}
