package com.snsecurity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.snsecurity.dto.SyntheseTrimestrielle;
import com.snsecurity.exception.RegleMetierException;
import com.snsecurity.model.Categorie;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.StatutSignalement;
import com.snsecurity.repository.SignalementRepository;

@ExtendWith(MockitoExtension.class)
class SyntheseServiceTest {

    @Mock
    private SignalementRepository signalementRepository;

    @InjectMocks
    private SyntheseService syntheseService;

    private final Categorie voirie = Categorie.builder().id(1L).nom("Voirie").build();
    private final Categorie hygiene = Categorie.builder().id(2L).nom("Hygiene").build();

    @Test
    void compteLesPlaintesDuTrimestreParStatutEtParCategorie() {
        LocalDateTime t0 = LocalDateTime.of(2026, 1, 10, 9, 0);
        when(signalementRepository.findByDateCreationGreaterThanEqualAndDateCreationLessThan(any(), any())).thenReturn(List.of(
                Signalement.builder().categorie(voirie).statut(StatutSignalement.RESOLU)
                        .dateCreation(t0).dateResolution(t0.plusDays(10)).build(),
                Signalement.builder().categorie(voirie).statut(StatutSignalement.REJETE)
                        .dateCreation(t0).dateMiseAJour(t0.plusDays(30)).build(),
                Signalement.builder().categorie(hygiene).statut(StatutSignalement.EN_COURS)
                        .dateCreation(t0).build()));

        SyntheseTrimestrielle s = syntheseService.calculer(2026, 1);

        assertThat(s.getRecus()).isEqualTo(3);
        assertThat(s.getResolus()).isEqualTo(1);
        assertThat(s.getNonFondes()).isEqualTo(1);
        assertThat(s.getOuverts()).isEqualTo(1);
        assertThat(s.getEnRetard()).isEqualTo(1);
        assertThat(s.getCloturesDansLeDelai()).isEqualTo(1);
        assertThat(s.getDelaiMoyenJours()).isEqualTo(20.0);
        assertThat(s.getFin()).isEqualTo(java.time.LocalDate.of(2026, 3, 31));
        assertThat(s.getParCategorie()).extracting(SyntheseTrimestrielle.Ligne::categorie).containsExactly("Hygiene", "Voirie");
    }

    @Test
    void trimestreInvalide_estRefuse() {
        assertThatThrownBy(() -> syntheseService.calculer(2026, 5)).isInstanceOf(RegleMetierException.class);
    }
}
