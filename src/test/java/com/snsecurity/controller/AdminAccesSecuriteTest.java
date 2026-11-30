package com.snsecurity.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

// Verifie la regle de securite centrale du memoire : /admin/** (et
// /uploads/**, qui porte les preuves jointes) doit rester inaccessible
// sans authentification ROLE_ADMIN, alors que les pages citoyen restent
// publiques.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminAccesSecuriteTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void dashboard_sansAuthentification_estRedirigeVersLeLogin() throws Exception {
        mockMvc.perform(get("/admin/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/admin/login"));
    }

    @Test
    // Le compte "admin" existe en base (DataInitializer) : son perimetre (sa
    // commune) est lu en base a chaque requete.
    @WithMockUser(username = "admin", roles = "ADMIN")
    void dashboard_avecRoleAdmin_estAccessible() throws Exception {
        mockMvc.perform(get("/admin/dashboard"))
                .andExpect(status().isOk());
    }

    @Test
    // Le compte "admin" existe en base (DataInitializer) : son perimetre (sa
    // commune) est lu en base a chaque requete.
    @WithMockUser(username = "admin", roles = "ADMIN")
    void pagesDuBackOffice_avecRoleAdmin_sontAccessibles() throws Exception {
        for (String url : new String[]{"/admin/signalements", "/admin/carte", "/admin/carte/donnees",
                "/admin/categories", "/admin/utilisateurs", "/admin/utilisateurs/nouveau", "/admin/signalements/export",
                "/admin/synthese"}) {
            mockMvc.perform(get(url)).andExpect(status().isOk());
        }
    }

    // Un agent n'administre ni les comptes ni les categories : Spring Security
    // le renvoie vers la page "acces refuse" (403) avant meme le controller.
    @Test
    @WithMockUser(roles = "AGENT")
    void gestionDesUtilisateursEtCategories_avecRoleAgent_estRefusee() throws Exception {
        mockMvc.perform(get("/admin/utilisateurs")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/categories")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/synthese")).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/signalements/1/assigner").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    void suivi_estPublicSansAuthentification() throws Exception {
        mockMvc.perform(get("/suivi")).andExpect(status().isOk());
    }

    @Test
    void uploads_sansAuthentification_estRedirigeVersLeLogin() throws Exception {
        mockMvc.perform(get("/uploads/quelconque.jpg"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/admin/login"));
    }

    @Test
    void accueil_estPublicSansAuthentification() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk());
    }

    // Le depot exige desormais un compte citoyen : redirection vers /connexion.
    @Test
    void formulaireDeSignalement_sansCompte_redirigeVersLaConnexion() throws Exception {
        mockMvc.perform(get("/signaler"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/connexion"));
    }
}
