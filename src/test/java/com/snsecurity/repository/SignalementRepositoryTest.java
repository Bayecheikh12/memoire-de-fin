package com.snsecurity.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.PageRequest;

import com.snsecurity.dto.FiltreSignalement;
import com.snsecurity.model.Categorie;
import com.snsecurity.model.FichierPreuve;
import com.snsecurity.model.Role;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.StatutSignalement;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.service.Perimetre;

// @DataJpaTest ne charge que la couche JPA et remplace automatiquement le
// datasource PostgreSQL par une base H2 en memoire : on ne touche jamais a
// sn_security_db en lancant les tests.
@DataJpaTest
class SignalementRepositoryTest {

    @Autowired
    private SignalementRepository signalementRepository;

    @Autowired
    private CategorieRepository categorieRepository;

    @Autowired
    private UtilisateurAdminRepository utilisateurAdminRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void rechercher_filtreParStatutEtCategorie() {
        Categorie voirie = categorieRepository.save(Categorie.builder().nom("Voirie").build());
        Categorie eclairage = categorieRepository.save(Categorie.builder().nom("Eclairage").build());

        signalementRepository.save(creerSignalement("Nid de poule", voirie, StatutSignalement.NOUVEAU));
        signalementRepository.save(creerSignalement("Lampadaire casse", eclairage, StatutSignalement.EN_COURS));
        signalementRepository.save(creerSignalement("Route degradee", voirie, StatutSignalement.NOUVEAU));

        FiltreSignalement filtre = new FiltreSignalement();
        filtre.setStatut(StatutSignalement.NOUVEAU);
        filtre.setCategorieId(voirie.getId());

        var page = signalementRepository.findAll(
                SignalementSpecifications.selon(filtre, Perimetre.global()), PageRequest.of(0, 15));

        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).extracting(Signalement::getTitre)
                .containsExactlyInAnyOrder("Nid de poule", "Route degradee");
    }

    @Test
    void compterParCategorie_retourneLeBonTotal() {
        Categorie voirie = categorieRepository.save(Categorie.builder().nom("Voirie").build());
        signalementRepository.save(creerSignalement("A", voirie, StatutSignalement.NOUVEAU));
        signalementRepository.save(creerSignalement("B", voirie, StatutSignalement.NOUVEAU));

        var stats = signalementRepository.compterParCategorie();

        assertThat(stats).hasSize(1);
        assertThat(stats.get(0).getNom()).isEqualTo("Voirie");
        assertThat(stats.get(0).getTotal()).isEqualTo(2L);
    }

    @Test
    void findById_chargeLesFichiersGraceALEntityGraph() {
        Categorie voirie = categorieRepository.save(Categorie.builder().nom("Voirie").build());
        Signalement signalement = creerSignalement("Nid de poule", voirie, StatutSignalement.NOUVEAU);
        signalement.ajouterFichier(FichierPreuve.builder()
                .nomOriginal("photo.jpg")
                .nomStocke("uuid-1.jpg")
                .typeMime("image/jpeg")
                .taille(1024)
                .build());
        Signalement sauvegarde = signalementRepository.save(signalement);

        // On vide le contexte de persistance : sans @EntityGraph, lire
        // fichiers ci-dessous re-emettrait une requete paresseuse qui,
        // avec open-in-view=false, echouerait une fois hors transaction.
        entityManager.flush();
        entityManager.clear();

        Signalement recharge = signalementRepository.findById(sauvegarde.getId()).orElseThrow();

        assertThat(recharge.getFichiers()).hasSize(1);
        assertThat(recharge.getFichiers().get(0).getNomOriginal()).isEqualTo("photo.jpg");
    }

    @Test
    void selon_motCleSansAutreFiltre_chercheDansTitreSansTenirCompteDeLaCasse() {
        Categorie voirie = categorieRepository.save(Categorie.builder().nom("Voirie").build());
        signalementRepository.save(creerSignalement("Nid de POULE", voirie, StatutSignalement.NOUVEAU));
        signalementRepository.save(creerSignalement("Lampadaire casse", voirie, StatutSignalement.NOUVEAU));
        FiltreSignalement filtre = new FiltreSignalement();
        filtre.setMotCle("  poule ");

        var resultat = signalementRepository.findAll(SignalementSpecifications.selon(filtre, Perimetre.global()));

        assertThat(resultat).extracting(Signalement::getTitre).containsExactly("Nid de POULE");
    }

    @Test
    void selon_perimetreAgent_limiteASesCategoriesEtASesSignalementsAssignes() {
        Categorie voirie = categorieRepository.save(Categorie.builder().nom("Voirie").build());
        Categorie eclairage = categorieRepository.save(Categorie.builder().nom("Eclairage").build());
        UtilisateurAdmin agent = utilisateurAdminRepository.save(UtilisateurAdmin.builder()
                .username("agent").password("hash").role(Role.AGENT).build());

        signalementRepository.save(creerSignalement("Dans ma categorie", voirie, StatutSignalement.NOUVEAU));
        signalementRepository.save(creerSignalement("Hors categorie", eclairage, StatutSignalement.NOUVEAU));
        Signalement assigne = creerSignalement("Hors categorie mais assigne", eclairage, StatutSignalement.EN_COURS);
        assigne.setAgentAssigne(agent);
        signalementRepository.save(assigne);

        Perimetre perimetre = Perimetre.agent(agent.getId(), Set.of(voirie.getId()));
        var resultat = signalementRepository.findAll(SignalementSpecifications.selon(new FiltreSignalement(), perimetre));

        assertThat(resultat).extracting(Signalement::getTitre)
                .containsExactlyInAnyOrder("Dans ma categorie", "Hors categorie mais assigne");
    }

    @Test
    void selon_perimetreAgent_voitAussiLesAutreNonAssignes() {
        Categorie voirie = categorieRepository.save(Categorie.builder().nom("Voirie").build());
        Categorie autre = categorieRepository.save(Categorie.builder().nom(Categorie.NOM_AUTRE).build());
        UtilisateurAdmin agent = utilisateurAdminRepository.save(UtilisateurAdmin.builder()
                .username("agent").password("hash").role(Role.AGENT).build());
        UtilisateurAdmin collegue = utilisateurAdminRepository.save(UtilisateurAdmin.builder()
                .username("collegue").password("hash").role(Role.AGENT).build());

        signalementRepository.save(creerSignalement("Autre non assigne", autre, StatutSignalement.NOUVEAU));
        Signalement prisParUnCollegue = creerSignalement("Autre deja pris", autre, StatutSignalement.EN_COURS);
        prisParUnCollegue.setAgentAssigne(collegue);
        signalementRepository.save(prisParUnCollegue);

        Perimetre perimetre = Perimetre.agent(agent.getId(), Set.of(voirie.getId()), autre.getId());
        var resultat = signalementRepository.findAll(SignalementSpecifications.selon(new FiltreSignalement(), perimetre));

        assertThat(resultat).extracting(Signalement::getTitre).containsExactly("Autre non assigne");
        assertThat(perimetre.couvre(resultat.get(0))).isTrue();
        assertThat(perimetre.couvre(prisParUnCollegue)).isFalse();
    }

    private Signalement creerSignalement(String titre, Categorie categorie, StatutSignalement statut) {
        return Signalement.builder()
                .titre(titre)
                .description("Description de test")
                .localisation("Quartier test")
                .categorie(categorie)
                .statut(statut)
                .build();
    }
}
