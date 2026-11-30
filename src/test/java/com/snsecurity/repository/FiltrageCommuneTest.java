package com.snsecurity.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import com.snsecurity.dto.FiltreSignalement;
import com.snsecurity.dto.Statistiques;
import com.snsecurity.dto.SyntheseTrimestrielle;
import com.snsecurity.model.Categorie;
import com.snsecurity.model.Commune;
import com.snsecurity.model.Role;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.StatutSignalement;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.service.Perimetre;
import com.snsecurity.service.StatistiqueService;
import com.snsecurity.service.SyntheseService;

// Cloisonnement des donnees par commune, verifie directement sur les requetes
// (H2) : liste/carte/export (Specification), statistiques et synthese.
@DataJpaTest
@Import({StatistiqueService.class, SyntheseService.class})
class FiltrageCommuneTest {

    @Autowired
    private CommuneRepository communeRepository;

    @Autowired
    private CategorieRepository categorieRepository;

    @Autowired
    private SignalementRepository signalementRepository;

    @Autowired
    private UtilisateurAdminRepository utilisateurAdminRepository;

    @Autowired
    private StatistiqueService statistiqueService;

    @Autowired
    private SyntheseService syntheseService;

    private Commune thiaroye;
    private Commune yeumbeul;
    private Categorie voirieThiaroye;
    private Categorie voirieYeumbeul;

    @BeforeEach
    void setUp() {
        thiaroye = communeRepository.save(Commune.builder().nom("Thiaroye-sur-Mer").code("THIAROYE-SUR-MER").build());
        yeumbeul = communeRepository.save(Commune.builder().nom("Yeumbeul Nord").code("YEUMBEUL-NORD").build());
        // Meme nom de categorie dans deux communes : autorise depuis le multi-communes
        voirieThiaroye = categorieRepository.save(Categorie.builder().nom("Voirie").commune(thiaroye).build());
        voirieYeumbeul = categorieRepository.save(Categorie.builder().nom("Voirie").commune(yeumbeul).build());

        signalementRepository.save(signalement("Nid de poule Thiaroye", voirieThiaroye, StatutSignalement.NOUVEAU));
        signalementRepository.save(signalement("Route degradee Thiaroye", voirieThiaroye, StatutSignalement.RESOLU));
        signalementRepository.save(signalement("Nid de poule Yeumbeul", voirieYeumbeul, StatutSignalement.NOUVEAU));
    }

    @Test
    void perimetreAdministrateur_neVoitQueLesSignalementsDeSaCommune() {
        var resultat = signalementRepository.findAll(
                SignalementSpecifications.selon(new FiltreSignalement(), Perimetre.commune(thiaroye.getId())));

        assertThat(resultat).extracting(Signalement::getTitre)
                .containsExactlyInAnyOrder("Nid de poule Thiaroye", "Route degradee Thiaroye");
    }

    @Test
    void perimetreGlobal_superAdministrateur_voitToutesLesCommunes() {
        var resultat = signalementRepository.findAll(
                SignalementSpecifications.selon(new FiltreSignalement(), Perimetre.global()));

        assertThat(resultat).hasSize(3);
    }

    @Test
    void filtreParCategorieDUneAutreCommune_neRenvoieRien() {
        // Un admin de Thiaroye qui forge ?categorieId=<categorie de Yeumbeul>
        FiltreSignalement filtre = new FiltreSignalement();
        filtre.setCategorieId(voirieYeumbeul.getId());

        var resultat = signalementRepository.findAll(
                SignalementSpecifications.selon(filtre, Perimetre.commune(thiaroye.getId())));

        assertThat(resultat).isEmpty();
    }

    @Test
    void perimetreAgent_restreintASaCommune_memeSiUnSignalementDAilleursLuiEstAssigne() {
        UtilisateurAdmin agent = utilisateurAdminRepository.save(UtilisateurAdmin.builder()
                .username("agent-thiaroye").password("hash").role(Role.AGENT).commune(thiaroye).build());
        // Donnee incoherente (assignation a travers les communes) : le filtre
        // par commune doit quand meme l'ecarter.
        Signalement ailleurs = signalement("Assigne mais ailleurs", voirieYeumbeul, StatutSignalement.EN_COURS);
        ailleurs.setAgentAssigne(agent);
        signalementRepository.save(ailleurs);

        Perimetre perimetre = Perimetre.agent(thiaroye.getId(), agent.getId(), Set.of(voirieThiaroye.getId()), null);
        var resultat = signalementRepository.findAll(SignalementSpecifications.selon(new FiltreSignalement(), perimetre));

        assertThat(resultat).extracting(Signalement::getTitre)
                .containsExactlyInAnyOrder("Nid de poule Thiaroye", "Route degradee Thiaroye");
        assertThat(perimetre.couvre(ailleurs)).isFalse();
    }

    @Test
    void couvre_refuseUnSignalementDUneAutreCommune() {
        Signalement deYeumbeul = signalementRepository.findAll().stream()
                .filter(s -> s.getTitre().equals("Nid de poule Yeumbeul")).findFirst().orElseThrow();

        assertThat(Perimetre.commune(thiaroye.getId()).couvre(deYeumbeul)).isFalse();
        assertThat(Perimetre.commune(yeumbeul.getId()).couvre(deYeumbeul)).isTrue();
        assertThat(Perimetre.global().couvre(deYeumbeul)).isTrue();
    }

    @Test
    void statistiques_dUneCommune_neComptentQueSesSignalements() {
        Statistiques thiaroyeStats = statistiqueService.calculer(Perimetre.commune(thiaroye.getId()));
        Statistiques globales = statistiqueService.calculer(Perimetre.global());

        assertThat(thiaroyeStats.getTotal()).isEqualTo(2);
        assertThat(thiaroyeStats.getResolus()).isEqualTo(1);
        assertThat(globales.getTotal()).isEqualTo(3);
    }

    @Test
    void synthese_dUneCommune_neComptentQueSesSignalements() {
        LocalDate aujourdhui = LocalDate.now();
        int trimestre = (aujourdhui.getMonthValue() - 1) / 3 + 1;

        SyntheseTrimestrielle synthese = syntheseService.calculer(aujourdhui.getYear(), trimestre, yeumbeul.getId());

        assertThat(synthese.getRecus()).isEqualTo(1);
    }

    @Test
    void categories_sontListeesParCommune() {
        assertThat(categorieRepository.findByCommuneIdOrderByNomAsc(thiaroye.getId()))
                .containsExactly(voirieThiaroye);
        assertThat(categorieRepository.findByIdAndCommuneId(voirieYeumbeul.getId(), thiaroye.getId())).isEmpty();
    }

    @Test
    void statistiquesParCommuneEtStatut_regroupentParCommune() {
        var lignes = signalementRepository.compterParCommuneEtStatut();

        long totalThiaroye = lignes.stream().filter(l -> l.getCommuneId().equals(thiaroye.getId()))
                .mapToLong(SignalementRepository.StatutParCommune::getTotal).sum();
        long totalYeumbeul = lignes.stream().filter(l -> l.getCommuneId().equals(yeumbeul.getId()))
                .mapToLong(SignalementRepository.StatutParCommune::getTotal).sum();
        assertThat(totalThiaroye).isEqualTo(2);
        assertThat(totalYeumbeul).isEqualTo(1);
    }

    private Signalement signalement(String titre, Categorie categorie, StatutSignalement statut) {
        return Signalement.builder()
                .titre(titre)
                .description("Description de test")
                .localisation("Quartier test")
                .categorie(categorie)
                .commune(categorie.getCommune())
                .statut(statut)
                .build();
    }
}
