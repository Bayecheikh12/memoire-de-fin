package com.snsecurity.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.snsecurity.model.Commune;
import com.snsecurity.model.Role;
import com.snsecurity.model.UtilisateurAdmin;

public interface UtilisateurAdminRepository extends JpaRepository<UtilisateurAdmin, Long> {

    // Utilise a l'authentification et pour calculer le perimetre d'un agent
    // (d'ou le chargement des categories et de la commune dans la meme requete).
    @EntityGraph(attributePaths = {"categories", "commune"})
    Optional<UtilisateurAdmin> findByUsername(String username);

    @EntityGraph(attributePaths = {"categories"})
    List<UtilisateurAdmin> findAllByOrderByUsernameAsc();

    // Comptes d'une commune (ecran "Utilisateurs" de l'administrateur).
    @EntityGraph(attributePaths = {"categories"})
    List<UtilisateurAdmin> findByCommuneIdOrderByUsernameAsc(Long communeId);

    @EntityGraph(attributePaths = {"categories", "commune"})
    Optional<UtilisateurAdmin> findWithCategoriesById(Long id);

    List<UtilisateurAdmin> findByActifTrueOrderByNomCompletAsc();

    // Liste "Assigner a" : comptes actifs de la commune du signalement.
    List<UtilisateurAdmin> findByCommuneIdAndActifTrueOrderByNomCompletAsc(Long communeId);

    List<UtilisateurAdmin> findByCommuneIdAndRoleInOrderByUsernameAsc(Long communeId, Collection<Role> roles);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByCategoriesId(Long categorieId);

    boolean existsByRole(Role role);

    boolean existsByCommuneIdAndRole(Long communeId, Role role);

    // Statistiques du super-administrateur : comptes par commune et par role.
    @Query("""
            select u.commune.id as communeId, u.role as role, count(u) as total
            from UtilisateurAdmin u
            where u.commune is not null
            group by u.commune.id, u.role
            """)
    List<CompteParCommune> compterParCommune();

    interface CompteParCommune {
        Long getCommuneId();
        Role getRole();
        Long getTotal();
    }

    // Migration : rattache les comptes d'avant le multi-communes (sauf le
    // super-administrateur, qui n'a pas de commune).
    @Modifying
    @Query("update UtilisateurAdmin u set u.commune = :commune where u.commune is null and u.role <> :exclu")
    int rattacherSansCommune(@Param("commune") Commune commune, @Param("exclu") Role exclu);
}
