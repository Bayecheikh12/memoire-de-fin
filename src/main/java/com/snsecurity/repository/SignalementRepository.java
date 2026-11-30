package com.snsecurity.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import com.snsecurity.model.Signalement;
import com.snsecurity.model.StatutSignalement;

// Les recherches filtrees passent par JpaSpecificationExecutor (voir
// SignalementSpecifications) : un critere absent n'est tout simplement pas
// ajoute a la requete, au lieu d'un "(:param is null or ...)" que PostgreSQL
// refuse quand le parametre texte est null (type inconnu).
public interface SignalementRepository extends JpaRepository<Signalement, Long>, JpaSpecificationExecutor<Signalement> {

    // Page /suivi (citoyen) : on precharge categorie + fichiers dans la
    // meme requete, car open-in-view=false interdit tout acces paresseux
    // une fois la transaction du service terminee.
    @EntityGraph(attributePaths = {"categorie", "fichiers"})
    Optional<Signalement> findByReference(String reference);

    // Redeclaration de la methode findById fournie par JpaRepository :
    // meme signature, on ajoute juste l'EntityGraph pour que le detail
    // admin (fichiers joints, agent assigne) soit dispo sans requete supplementaire.
    @Override
    @EntityGraph(attributePaths = {"categorie", "fichiers", "agentAssigne"})
    Optional<Signalement> findById(Long id);

    // Memes redeclarations pour les recherches filtrees : la liste, l'export
    // et la carte affichent la categorie et l'agent de chaque ligne.
    @Override
    @EntityGraph(attributePaths = {"categorie", "agentAssigne"})
    Page<Signalement> findAll(Specification<Signalement> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"categorie", "agentAssigne"})
    List<Signalement> findAll(Specification<Signalement> spec, Sort sort);

    // Synthese trimestrielle : plaintes recues sur une periode.
    @EntityGraph(attributePaths = {"categorie"})
    List<Signalement> findByDateCreationGreaterThanEqualAndDateCreationLessThan(java.time.LocalDateTime debut,
                                                                              java.time.LocalDateTime fin);

    // Numerotation annuelle des references (001/2026, 002/2026...) : nombre de
    // signalements deja crees sur la periode [debut, fin[.
    long countByDateCreationGreaterThanEqualAndDateCreationLessThan(java.time.LocalDateTime debut,
                                                                    java.time.LocalDateTime fin);

    // Synthese trimestrielle d'une commune.
    @EntityGraph(attributePaths = {"categorie"})
    List<Signalement> findByCommuneIdAndDateCreationGreaterThanEqualAndDateCreationLessThan(Long communeId,
                                                                                          java.time.LocalDateTime debut,
                                                                                          java.time.LocalDateTime fin);

    // "Mes signalements" du citoyen connecte.
    @EntityGraph(attributePaths = {"categorie"})
    List<Signalement> findByCitoyenIdOrderByDateCreationDesc(Long citoyenId);

    @EntityGraph(attributePaths = {"categorie", "fichiers"})
    Optional<Signalement> findByIdAndCitoyenId(Long id, Long citoyenId);

    long countByStatut(StatutSignalement statut);

    // Statistiques du super-administrateur : signalements par commune et statut.
    @Query("""
            select s.commune.id as communeId, s.statut as statut, count(s) as total
            from Signalement s
            where s.commune is not null
            group by s.commune.id, s.statut
            """)
    List<StatutParCommune> compterParCommuneEtStatut();

    interface StatutParCommune {
        Long getCommuneId();
        StatutSignalement getStatut();
        Long getTotal();
    }

    // Suppression d'un compte citoyen (droit a l'effacement) : ses signalements
    // sont conserves mais deviennent anonymes et ne sont plus lies au compte.
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Signalement s
            set s.anonyme = true, s.nomDeclarant = null, s.emailDeclarant = null,
                s.telephoneDeclarant = null, s.citoyen = null
            where s.citoyen.id = :citoyenId
            """)
    int anonymiserSignalementsDuCitoyen(@org.springframework.data.repository.query.Param("citoyenId") Long citoyenId);

    // Migration : rattache les signalements d'avant le multi-communes.
    @org.springframework.data.jpa.repository.Modifying
    @Query("update Signalement s set s.commune = :commune where s.commune is null")
    int rattacherSansCommune(@org.springframework.data.repository.query.Param("commune") com.snsecurity.model.Commune commune);

    boolean existsByCategorieId(Long categorieId);

    // Compteur par categorie pour la page d'accueil : une projection en
    // lecture (pas d'entite chargee), conformement au point d'amelioration
    // n2 (eviter de naviguer une collection paresseuse depuis Categorie).
    @Query("""
            select c.id as categorieId, c.nom as nom, count(s) as total
            from Signalement s join s.categorie c
            group by c.id, c.nom
            order by total desc
            """)
    List<CategorieStat> compterParCategorie();

    interface CategorieStat {
        Long getCategorieId();
        String getNom();
        Long getTotal();
    }
}
