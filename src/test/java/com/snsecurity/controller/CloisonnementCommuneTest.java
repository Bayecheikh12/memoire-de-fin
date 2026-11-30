package com.snsecurity.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import com.snsecurity.model.Categorie;
import com.snsecurity.model.Commune;
import com.snsecurity.model.HistoriqueStatut;
import com.snsecurity.model.Role;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.StatutSignalement;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.repository.CategorieRepository;
import com.snsecurity.repository.CommuneRepository;
import com.snsecurity.repository.HistoriqueStatutRepository;
import com.snsecurity.repository.SignalementRepository;
import com.snsecurity.repository.UtilisateurAdminRepository;

// Cloisonnement de bout en bout (vraie configuration Spring, H2) : un admin
// ou un agent d'une commune n'atteint jamais les donnees d'une autre commune,
// meme en forgeant les identifiants dans l'URL.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CloisonnementCommuneTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CommuneRepository communeRepository;

    @Autowired
    private CategorieRepository categorieRepository;

    @Autowired
    private SignalementRepository signalementRepository;

    @Autowired
    private UtilisateurAdminRepository utilisateurAdminRepository;

    @Autowired
    private HistoriqueStatutRepository historiqueStatutRepository;

    private Commune pilote;
    private Commune autreCommune;
    private Categorie categorieAutreCommune;
    private Signalement signalementPilote;
    private Signalement signalementAutreCommune;
    private UtilisateurAdmin adminAutreCommune;
    private UtilisateurAdmin agentAutreCommune;

    @BeforeEach
    void setUp() {
        // Commune pilote et compte "admin" crees au demarrage (CommuneMigration, DataInitializer)
        pilote = utilisateurAdminRepository.findByUsername("admin").orElseThrow().getCommune();
        Categorie categoriePilote = categorieRepository.findByCommuneIdOrderByNomAsc(pilote.getId()).get(0);

        autreCommune = communeRepository.save(Commune.builder().nom("Yeumbeul Nord").code("YEUMBEUL-NORD").build());
        categorieAutreCommune = categorieRepository.save(Categorie.builder().nom("Voirie").commune(autreCommune).build());
        adminAutreCommune = utilisateurAdminRepository.save(UtilisateurAdmin.builder()
                .username("admin-yeumbeul").password("hash").nomComplet("Admin Yeumbeul")
                .role(Role.ADMIN).commune(autreCommune).build());
        agentAutreCommune = utilisateurAdminRepository.save(UtilisateurAdmin.builder()
                .username("agent-yeumbeul").password("hash").nomComplet("Agent Yeumbeul")
                .role(Role.AGENT).commune(autreCommune).build());

        signalementPilote = signalementRepository.save(signalement("Signalement pilote", categoriePilote, "100001/2099"));
        signalementAutreCommune = signalementRepository.save(signalement("Signalement Yeumbeul", categorieAutreCommune, "100002/2099"));
    }

    @Test
    void adminDUneCommune_neVoitPasLaListeDUneAutre() throws Exception {
        MvcResult resultat = mockMvc.perform(get("/admin/signalements").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn();

        @SuppressWarnings("unchecked")
        Page<Signalement> page = (Page<Signalement>) resultat.getModelAndView().getModel().get("page");
        List<String> titres = page.getContent().stream().map(Signalement::getTitre).toList();
        assertThat(titres).contains("Signalement pilote").doesNotContain("Signalement Yeumbeul");
    }

    @Test
    void adminDUneCommune_nepeutOuvrirNiModifierLeSignalementDUneAutre() throws Exception {
        mockMvc.perform(get("/admin/signalements/" + signalementAutreCommune.getId()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/signalements/" + signalementAutreCommune.getId() + "/statut")
                        .with(user("admin").roles("ADMIN")).with(csrf())
                        .param("statut", "RESOLU").param("reponseAdmin", "Tentative"))
                .andExpect(status().isForbidden());
        assertThat(signalementRepository.findById(signalementAutreCommune.getId()).orElseThrow().getStatut())
                .isEqualTo(StatutSignalement.NOUVEAU);

        // Le bon administrateur, lui, y accede
        mockMvc.perform(get("/admin/signalements/" + signalementAutreCommune.getId())
                        .with(user("admin-yeumbeul").roles("ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void adminDUneCommune_neVoitNiLesComptesNiLesCategoriesDUneAutre() throws Exception {
        mockMvc.perform(get("/admin/utilisateurs/" + adminAutreCommune.getId() + "/modifier").with(user("admin").roles("ADMIN")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/admin/categories/" + categorieAutreCommune.getId() + "/modifier").with(user("admin").roles("ADMIN")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/admin/utilisateurs").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("admin-yeumbeul"))));
    }

    @Test
    void adminNePeutPasAssignerUnAgentDUneAutreCommune() throws Exception {
        mockMvc.perform(post("/admin/signalements/" + signalementPilote.getId() + "/assigner")
                        .with(user("admin").roles("ADMIN")).with(csrf())
                        .param("agentId", agentAutreCommune.getId().toString()))
                .andExpect(status().isNotFound());
        assertThat(signalementRepository.findById(signalementPilote.getId()).orElseThrow().getAgentAssigne()).isNull();
    }

    @Test
    void agentDUneAutreCommune_neVoitPasLeSignalementPilote() throws Exception {
        mockMvc.perform(get("/admin/signalements/" + signalementPilote.getId()).with(user("agent-yeumbeul").roles("AGENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void changementDeStatut_ajouteUneLigneDHistorique_visibleAuSuivi() throws Exception {
        mockMvc.perform(post("/admin/signalements/" + signalementPilote.getId() + "/statut")
                        .with(user("admin").roles("ADMIN")).with(csrf())
                        .param("statut", "EN_COURS").param("reponseAdmin", "Equipe envoyee."))
                .andExpect(status().is3xxRedirection());

        List<HistoriqueStatut> historique = historiqueStatutRepository
                .findBySignalementIdOrderByDateAscIdAsc(signalementPilote.getId());
        assertThat(historique).hasSize(1);
        assertThat(historique.get(0).getAncienStatut()).isEqualTo(StatutSignalement.NOUVEAU);
        assertThat(historique.get(0).getNouveauStatut()).isEqualTo(StatutSignalement.EN_COURS);
        assertThat(historique.get(0).getAuteur()).isEqualTo("Administrateur");

        // Detail admin : l'auteur est affiche ; suivi citoyen : jamais.
        mockMvc.perform(get("/admin/signalements/" + signalementPilote.getId()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Historique des statuts")))
                .andExpect(content().string(containsString("par <span>Administrateur</span>")));
        mockMvc.perform(get("/suivi").param("reference", signalementPilote.getReference()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Historique")))
                .andExpect(content().string(not(containsString("par <span>Administrateur</span>"))));
    }

    @Test
    void compteDUneCommuneDesactivee_nePeutPlusSeConnecter() throws Exception {
        UtilisateurAdmin admin = utilisateurAdminRepository.findById(adminAutreCommune.getId()).orElseThrow();
        admin.setPassword(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode("MotDePasse123"));
        utilisateurAdminRepository.save(admin);
        autreCommune.setActif(false);
        communeRepository.save(autreCommune);

        mockMvc.perform(post("/admin/login").with(csrf())
                        .param("username", "admin-yeumbeul").param("password", "MotDePasse123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/admin/login?error"));
    }

    private Signalement signalement(String titre, Categorie categorie, String reference) {
        return Signalement.builder()
                .titre(titre)
                .description("Description de test")
                .localisation("Quartier test")
                .categorie(categorie)
                .commune(categorie.getCommune())
                .reference(reference)
                .statut(StatutSignalement.NOUVEAU)
                .build();
    }
}
