package com.snsecurity.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import com.snsecurity.dto.Statistiques;
import com.snsecurity.model.Categorie;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.StatutSignalement;
import com.snsecurity.repository.CategorieRepository;
import com.snsecurity.repository.SignalementRepository;

// Les agregations sont ecrites en Criteria API : on les execute pour de vrai
// sur H2 pour verifier les GROUP BY et le respect du perimetre.
@DataJpaTest
@Import(StatistiqueService.class)
class StatistiqueServiceTest {

    @Autowired
    private StatistiqueService statistiqueService;

    @Autowired
    private SignalementRepository signalementRepository;

    @Autowired
    private CategorieRepository categorieRepository;

    private Categorie voirie;
    private Categorie eclairage;

    @BeforeEach
    void setUp() {
        voirie = categorieRepository.save(Categorie.builder().nom("Voirie").build());
        eclairage = categorieRepository.save(Categorie.builder().nom("Eclairage").build());
        LocalDateTime maintenant = LocalDateTime.now();

        signalementRepository.save(signalement(voirie, StatutSignalement.NOUVEAU, maintenant, null));
        signalementRepository.save(signalement(voirie, StatutSignalement.RESOLU,
                maintenant.minusDays(4), maintenant.minusDays(2)));
        signalementRepository.save(signalement(eclairage, StatutSignalement.RESOLU,
                maintenant.minusDays(10), maintenant.minusDays(6)));
    }

    @Test
    void calculer_perimetreGlobal_agregeTousLesSignalements() {
        Statistiques stats = statistiqueService.calculer(Perimetre.global());

        assertThat(stats.getTotal()).isEqualTo(3);
        assertThat(stats.getResolus()).isEqualTo(2);
        assertThat(stats.getTauxResolution()).isEqualTo(67);
        assertThat(stats.getParCategorie()).containsEntry("Voirie", 2L).containsEntry("Eclairage", 1L);
        // (2 jours + 4 jours) / 2
        assertThat(stats.getDelaiMoyenJours()).isEqualTo(3.0);
        assertThat(stats.getNonAssignes()).isEqualTo(1);
        assertThat(stats.getMoisLabels()).hasSize(12);
        assertThat(stats.getMoisValeurs().stream().mapToLong(Long::longValue).sum()).isEqualTo(3);
    }

    @Test
    void calculer_perimetreAgent_neCompteQueSesCategories() {
        Statistiques stats = statistiqueService.calculer(Perimetre.agent(99L, Set.of(eclairage.getId())));

        assertThat(stats.getTotal()).isEqualTo(1);
        assertThat(stats.getParCategorie()).containsOnlyKeys("Eclairage");
    }

    private Signalement signalement(Categorie categorie, StatutSignalement statut,
                                    LocalDateTime creation, LocalDateTime resolution) {
        return Signalement.builder()
                .titre("Test")
                .description("Description")
                .localisation("Quartier")
                .categorie(categorie)
                .statut(statut)
                .dateCreation(creation)
                .dateResolution(resolution)
                .build();
    }
}
