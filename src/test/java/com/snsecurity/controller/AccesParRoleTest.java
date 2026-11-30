package com.snsecurity.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.snsecurity.model.Categorie;
import com.snsecurity.model.Citoyen;
import com.snsecurity.model.Commune;
import com.snsecurity.model.Role;
import com.snsecurity.model.Signalement;
import com.snsecurity.repository.CategorieRepository;
import com.snsecurity.repository.CitoyenRepository;
import com.snsecurity.repository.CommuneRepository;
import com.snsecurity.repository.SignalementRepository;
import com.snsecurity.repository.UtilisateurAdminRepository;

// Acces par role sur les quatre espaces (/super-admin/**, /admin/**,
// /agent/**, /citoyen/**) et protections Spring Security : CSRF, BCrypt,
// regeneration de session, en-tetes X-Frame-Options et CSP.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AccesParRoleTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CommuneRepository communeRepository;

    @Autowired
    private CategorieRepository categorieRepository;

    @Autowired
    private CitoyenRepository citoyenRepository;

    @Autowired
    private SignalementRepository signalementRepository;

    @Autowired
    private UtilisateurAdminRepository utilisateurAdminRepository;

    // ---------- /super-admin/** ----------

    @Test
    void superAdmin_sansAuthentification_estRedirigeVersLeLogin() throws Exception {
        mockMvc.perform(get("/super-admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/admin/login"));
    }

    @Test
    void superAdmin_refuseAuxAdminsAgentsEtCitoyens() throws Exception {
        for (String role : new String[]{"ADMIN", "AGENT", "CITOYEN"}) {
            mockMvc.perform(get("/super-admin/communes").with(user("x").roles(role)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @WithMockUser(username = "superadmin", roles = "SUPER_ADMIN")
    void superAdmin_accedeASesEcrans_maisPasAuBackOfficeDUneCommune() throws Exception {
        Long piloteId = communePilote().getId();
        for (String url : new String[]{"/super-admin", "/super-admin/communes", "/super-admin/communes/nouvelle",
                "/super-admin/communes/" + piloteId + "/modifier", "/super-admin/communes/" + piloteId + "/administrateur"}) {
            mockMvc.perform(get(url)).andExpect(status().isOk());
        }
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "superadmin", roles = "SUPER_ADMIN")
    void superAdmin_creeUneCommuneAvecSesCategories_puisSonAdministrateur() throws Exception {
        mockMvc.perform(post("/super-admin/communes/nouvelle").with(csrf())
                        .param("nom", "Yeumbeul Nord").param("code", "yeumbeul-nord"))
                .andExpect(status().is3xxRedirection());
        Commune commune = communeRepository.findByCode("YEUMBEUL-NORD").orElseThrow();
        assertThat(categorieRepository.findByCommuneIdAndNom(commune.getId(), Categorie.NOM_AUTRE)).isPresent();

        // Le role envoye est ignore : un super-administrateur ne peut pas etre cree par formulaire
        mockMvc.perform(post("/super-admin/communes/" + commune.getId() + "/administrateur").with(csrf())
                        .param("username", "admin-yeumbeul").param("nomComplet", "Admin Yeumbeul")
                        .param("motDePasse", "MotDePasse123").param("role", "SUPER_ADMIN"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/super-admin/communes"));
        var admin = utilisateurAdminRepository.findByUsername("admin-yeumbeul").orElseThrow();
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.getCommune().getId()).isEqualTo(commune.getId());
        assertThat(admin.getPassword()).startsWith("$2").isNotEqualTo("MotDePasse123");

        mockMvc.perform(post("/super-admin/communes/" + commune.getId() + "/basculer-actif").with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(communeRepository.findById(commune.getId()).orElseThrow().isActif()).isFalse();
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void adminDeCommune_nePeutPasCreerDeSuperAdministrateur() throws Exception {
        mockMvc.perform(post("/admin/utilisateurs/nouveau").with(csrf())
                        .param("username", "pirate").param("nomComplet", "Pirate")
                        .param("motDePasse", "MotDePasse123").param("role", "SUPER_ADMIN"))
                .andExpect(status().isOk()); // formulaire reaffiche avec l'erreur
        assertThat(utilisateurAdminRepository.existsByUsername("pirate")).isFalse();
    }

    // ---------- /agent/** ----------

    @Test
    void espaceAgent_protegeParRole() throws Exception {
        mockMvc.perform(get("/agent"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/admin/login"));
        mockMvc.perform(get("/agent").with(user("agent").roles("AGENT")))
                .andExpect(redirectedUrl("/admin/dashboard"));
        mockMvc.perform(get("/agent").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/agent").with(user("x").roles("CITOYEN")))
                .andExpect(status().isForbidden());
    }

    // ---------- /admin/** ----------

    @Test
    void backOffice_refuseAuxCitoyens() throws Exception {
        mockMvc.perform(get("/admin/dashboard").with(user("771234567").roles("CITOYEN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/uploads/quelconque.jpg").with(user("771234567").roles("CITOYEN")))
                .andExpect(status().isForbidden());
    }

    // ---------- /citoyen/** ----------

    @Test
    void espaceCitoyen_sansAuthentification_redirigeVersLaConnexionCitoyen() throws Exception {
        mockMvc.perform(get("/citoyen/mes-signalements"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/connexion"));
        mockMvc.perform(get("/connexion")).andExpect(status().isOk());
        mockMvc.perform(get("/inscription")).andExpect(status().isOk());
    }

    @Test
    void espaceCitoyen_refuseAuBackOffice() throws Exception {
        for (String role : new String[]{"SUPER_ADMIN", "ADMIN", "AGENT"}) {
            mockMvc.perform(get("/citoyen/mes-signalements").with(user("admin").roles(role)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void citoyen_inscriptionConnexionEtMesSignalements() throws Exception {
        Commune pilote = communePilote();
        mockMvc.perform(post("/inscription").with(csrf())
                        .param("prenom", "Khady").param("nom", "Testeur")
                        .param("telephone", "77 000 11 22").param("email", "khady@example.com")
                        .param("motDePasse", "MotDePasse123").param("confirmation", "MotDePasse123")
                        .param("communeId", pilote.getId().toString())
                        .param("consentement", "true"))
                .andExpect(redirectedUrl("/connexion?inscrit="));

        Citoyen citoyen = citoyenRepository.findByTelephone("770001122").orElseThrow();
        assertThat(citoyen.getMotDePasse()).startsWith("$2").isNotEqualTo("MotDePasse123");

        // Connexion par telephone (ecrit autrement) : nouvelle session, role CITOYEN
        MockHttpSession session = new MockHttpSession();
        String idAvant = session.getId();
        MvcResult connexion = mockMvc.perform(post("/connexion").session(session).with(csrf())
                        .param("identifiant", "770001122").param("motDePasse", "MotDePasse123"))
                .andExpect(redirectedUrl("/citoyen/mes-signalements"))
                .andReturn();
        assertThat(connexion.getRequest().getSession().getId()).isNotEqualTo(idAvant);

        // Signalement anonyme depuis le compte : rattache au citoyen, sans identite
        Long categorieId = categorieRepository.findByCommuneIdOrderByNomAsc(pilote.getId()).stream()
                .filter(c -> !c.isAutre()).findFirst().orElseThrow().getId();
        mockMvc.perform(post("/signaler").with(user("770001122").roles("CITOYEN")).with(csrf())
                        .param("titre", "Lampadaire eteint rue 10")
                        .param("description", "Depuis une semaine.")
                        .param("localisation", "Thiaroye-sur-Mer, secteur 2")
                        .param("communeId", pilote.getId().toString())
                        .param("categorieId", categorieId.toString())
                        .param("anonyme", "true")
                        .param("nomDeclarant", "Khady Testeur"))
                .andExpect(status().is3xxRedirection());
        Signalement depose = signalementRepository.findByCitoyenIdOrderByDateCreationDesc(citoyen.getId()).get(0);
        assertThat(depose.isAnonyme()).isTrue();
        assertThat(depose.getNomDeclarant()).isNull();

        mockMvc.perform(get("/citoyen/mes-signalements").with(user("770001122").roles("CITOYEN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Lampadaire eteint rue 10")));
        mockMvc.perform(get("/citoyen/mes-signalements/" + depose.getId()).with(user("770001122").roles("CITOYEN")))
                .andExpect(status().isOk());

        // Les agents ne voient pas l'identite du citoyen anonyme
        mockMvc.perform(get("/admin/signalements/" + depose.getId()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Citoyen anonyme")))
                .andExpect(content().string(not(containsString("Khady"))))
                .andExpect(content().string(not(containsString("770001122"))));
    }

    @Test
    void citoyen_nePeutPasOuvrirLeSignalementDUnAutreCitoyen() throws Exception {
        Commune pilote = communePilote();
        Citoyen autre = citoyenRepository.save(Citoyen.builder().prenom("A").nom("B").telephone("780000000")
                .motDePasse("hash").commune(pilote).build());
        citoyenRepository.save(Citoyen.builder().prenom("C").nom("D").telephone("780000001")
                .motDePasse("hash").commune(pilote).build());
        Categorie categorie = categorieRepository.findByCommuneIdOrderByNomAsc(pilote.getId()).get(0);
        Signalement sien = signalementRepository.save(Signalement.builder().titre("T").description("D").localisation("L")
                .categorie(categorie).commune(pilote).citoyen(autre).reference("200001/2099").build());

        mockMvc.perform(get("/citoyen/mes-signalements/" + sien.getId()).with(user("780000001").roles("CITOYEN")))
                .andExpect(status().isNotFound());
    }

    // ---------- Protections Spring Security ----------

    @Test
    void enTetesDeSecurite_presentsSurLesPagesPubliquesEtCitoyennes() throws Exception {
        for (String url : new String[]{"/", "/connexion", "/admin/login"}) {
            MvcResult resultat = mockMvc.perform(get(url))
                    .andExpect(header().string("X-Frame-Options", "DENY"))
                    .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")))
                    .andReturn();
            // Aucun script inline autorise (seuls les styles le sont)
            String scriptSrc = java.util.Arrays.stream(resultat.getResponse().getHeader("Content-Security-Policy").split(";"))
                    .map(String::trim).filter(d -> d.startsWith("script-src")).findFirst().orElseThrow();
            assertThat(scriptSrc).startsWith("script-src 'self'").doesNotContain("unsafe-inline").doesNotContain("unsafe-eval");
        }
    }

    @Test
    void formulairesSansJetonCsrf_sontRefuses() throws Exception {
        mockMvc.perform(post("/signaler").param("titre", "x")).andExpect(status().isForbidden());
        mockMvc.perform(post("/inscription").param("nom", "x")).andExpect(status().isForbidden());
        mockMvc.perform(post("/connexion").param("identifiant", "x").param("motDePasse", "y"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/login").param("username", "admin").param("password", "TestPassword123!"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/super-admin/communes/nouvelle").with(user("superadmin").roles("SUPER_ADMIN"))
                        .param("nom", "X").param("code", "X"))
                .andExpect(status().isForbidden());
    }

    @Test
    void formulairesThymeleaf_contiennentLeJetonCsrf() throws Exception {
        for (String url : new String[]{"/admin/login", "/connexion", "/inscription"}) {
            mockMvc.perform(get(url)).andExpect(content().string(containsString("name=\"_csrf\"")));
        }
    }

    @Test
    void connexionBackOffice_regenereLaSessionEtRedirigeSelonLeRole() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String idAvant = session.getId();
        MvcResult resultat = mockMvc.perform(post("/admin/login").session(session).with(csrf())
                        .param("username", "superadmin").param("password", "SuperTest123!"))
                .andExpect(redirectedUrl("/super-admin"))
                .andReturn();
        assertThat(resultat.getRequest().getSession().getId()).isNotEqualTo(idAvant);

        mockMvc.perform(post("/admin/login").with(csrf())
                        .param("username", "admin").param("password", "TestPassword123!"))
                .andExpect(redirectedUrl("/admin/dashboard"));
    }

    @Test
    void motsDePasse_sontHachesEnBCrypt() {
        utilisateurAdminRepository.findAll().forEach(u ->
                assertThat(u.getPassword()).matches("^\\$2[aby]\\$\\d{2}\\$.{53}$"));
    }

    private Commune communePilote() {
        return utilisateurAdminRepository.findByUsername("admin").orElseThrow().getCommune();
    }
}
