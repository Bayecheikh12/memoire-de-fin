package com.snsecurity.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.snsecurity.model.Categorie;
import com.snsecurity.model.Commune;

// Les noms de categorie ne sont uniques que dans une commune : toute
// recherche par nom passe donc par la commune.
public interface CategorieRepository extends JpaRepository<Categorie, Long> {

    Optional<Categorie> findByCommuneIdAndNom(Long communeId, String nom);

    Optional<Categorie> findByIdAndCommuneId(Long id, Long communeId);

    List<Categorie> findByCommuneIdOrderByNomAsc(Long communeId);

    List<Categorie> findAllByOrderByNomAsc();

    // Formulaire citoyen : categories de toutes les communes actives, avec
    // leur commune (pour les regrouper par commune dans la liste).
    @EntityGraph(attributePaths = {"commune"})
    List<Categorie> findByCommuneActifTrueOrderByNomAsc();

    @Override
    @EntityGraph(attributePaths = {"commune"})
    Optional<Categorie> findById(Long id);

    boolean existsByCommuneId(Long communeId);

    // Migration : rattache les categories d'avant le multi-communes.
    @Modifying
    @Query("update Categorie c set c.commune = :commune where c.commune is null")
    int rattacherSansCommune(@Param("commune") Commune commune);
}
