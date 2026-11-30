package com.snsecurity.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.snsecurity.model.Categorie;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.StatutSignalement;

class ExportServiceTest {

    private final ExportService exportService = new ExportService();

    @Test
    void versCsv_neutraliseLesFormulesEtNExportePasLesCoordonneesDuDeclarant() {
        Signalement signalement = Signalement.builder()
                .reference("001/2026")
                .titre("=HYPERLINK(\"http://pirate\")")
                .localisation("Thiaroye-sur-Mer; secteur 3")
                .categorie(Categorie.builder().nom("Voirie").build())
                .statut(StatutSignalement.NOUVEAU)
                .nomDeclarant("Awa Diop")
                .emailDeclarant("awa@example.com")
                .dateCreation(LocalDateTime.of(2026, 3, 1, 10, 30))
                .build();

        String csv = new String(exportService.versCsv(List.of(signalement)), StandardCharsets.UTF_8);

        // Formule prefixee d'une apostrophe, guillemets internes doubles
        assertThat(csv).contains("\"'=HYPERLINK(\"\"http://pirate\"\")\"");
        // Le ; de la localisation reste dans sa cellule grace aux guillemets
        assertThat(csv).contains("\"Thiaroye-sur-Mer; secteur 3\"");
        assertThat(csv).doesNotContain("Awa Diop").doesNotContain("awa@example.com");
        assertThat(csv).contains("\"01/03/2026 10:30\"");
    }
}
