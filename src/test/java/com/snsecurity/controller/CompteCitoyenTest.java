package com.snsecurity.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.snsecurity.config.LimiteurTentativesConnexion;
import com.snsecurity.model.Categorie;
import com.snsecurity.model.Citoyen;
import com.snsecurity.model.Commune;
import com.snsecurity.model.Role;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.repository.CategorieRepository;
import com.snsecurity.repository.CitoyenRepository;
import com.snsecurity.repository.SignalementRepository;
import com.snsecurity.repository.UtilisateurAdminRepository;

// Compte citoyen obligatoire, anonymat vis-a-vis de la mairie, espace
// citoyen (mes signalements, profil, effacement) et protections de connexion.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CompteCitoyenTest {

    private static final String MOT_DE_PASSE = "MotDePasse123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CitoyenRepository citoyenRepository;

    @Autowired
    private CategorieRepository categorieRepository;

    @Autowired
    private SignalementRepository signalementRepository;

    @Autowired
    private UtilisateurAdminRepository utilisateurAdminRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Commune pilote;
    private Categorie categorie;
    private Citoyen awa;

    @BeforeEach
    void setUp() {
        pilote = utilisateurAdminRepository.findByUsername("admin").orElseThrow().getCommune();
        categorie = categorieRepository.findByCommuneIdOrderByNomAsc(pilote.getId()).stream()
                .filter(c -> !c.isAutre()).findFirst().orElseThrow();
        awa = creerCitoyen("Awa", "Ndoye", "761112233", "awa.ndoye@example.com");
    }

    // ---------- Inscription ----------

    @Test
    void inscription_reussie_avecConsentement() throws Exception {
        mockMvc.perform(inscription("762223344").param("consentement", "true"))
                .andExpect(redirectedUrl("/connexion?inscrit="));

        Citoyen cree = citoyenRepository.findByTelephone("762223344").orElseThrow();
        assertThat(cree.getMotDePasse()).startsWith("$2");
        assertThat(cree.getDateInscription()).isNotNull();
        assertThat(cree.getDateConsentement()).isNotNull();
        assertThat(cree.isActif()).isTrue();
    }

    @Test
    void inscription_sansConsentement_estRefusee() throws Exception {
        mockMvc.perform(inscription("763334455"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "consentement"))
                .andExpect(content().string(containsString("Vous devez accepter le traitement de vos données")));
        assertThat(citoyenRepository.findByTelephone("763334455")).isEmpty();
    }

    @Test
    void inscription_champsInvalides_messagesEnFrancais() throws Exception {
        mockMvc.perform(post("/inscription").with(csrf()).param("telephone", "abc").param("email", "pas-un-email")
                        .param("motDePasse", "court"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Le prénom est obligatoire")))
                .andExpect(content().string(containsString("Numéro de téléphone invalide")))
                .andExpect(content().string(containsString("Adresse e-mail invalide")))
                .andExpect(content().string(containsString("entre 8 et 72 caractères")));
    }

    @Test
    void inscription_telephoneDejaUtilise_estRefusee() throws Exception {
        mockMvc.perform(inscription("76 111 22 33").param("consentement", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Un compte existe déjà avec ce numéro de téléphone")));
    }

    // ---------- Connexion ----------

    @Test
    void connexion_parTelephoneOuEmail_etMauvaisMotDePasse() throws Exception {
        mockMvc.perform(connexion("76 111 22 33", MOT_DE_PASSE))
                .andExpect(redirectedUrl("/citoyen/mes-signalements"));
        mockMvc.perform(connexion("awa.ndoye@example.com", MOT_DE_PASSE))
                .andExpect(redirectedUrl("/citoyen/mes-signalements"));
        mockMvc.perform(connexion("761112233", "mauvais"))
                .andExpect(redirectedUrl("/connexion?erreur"));
    }

    @Test
    void connexion_bloqueeApresTropDEchecs_memeAvecLeBonMotDePasse() throws Exception {
        creerCitoyen("Bloque", "Test", "764445566", null);
        for (int i = 0; i < LimiteurTentativesConnexion.MAX_ECHECS; i++) {
            mockMvc.perform(connexion("764445566", "mauvais" + i)).andExpect(redirectedUrl("/connexion?erreur"));
        }
        mockMvc.perform(connexion("764445566", MOT_DE_PASSE))
                .andExpect(redirectedUrl("/connexion?bloque"));
    }

    // ---------- Depot ----------

    @Test
    void depot_sansConnexion_redirigeVersLaConnexion() throws Exception {
        mockMvc.perform(get("/signaler"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/connexion"));
        mockMvc.perform(post("/signaler").with(csrf()).param("titre", "x"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/connexion"));
    }

    @Test
    void depotAnonyme_identiteMasqueePourUnAgent_partout() throws Exception {
        UtilisateurAdmin agent = utilisateurAdminRepository.save(UtilisateurAdmin.builder()
                .username("agent-anonymat").password("hash").nomComplet("Agent Test").role(Role.AGENT)
                .commune(pilote).categories(new java.util.HashSet<>(Set.of(categorie))).build());

        Signalement depose = deposer(awa, true, "Fuite d'eau rue 12");

        assertThat(depose.getCitoyen().getId()).isEqualTo(awa.getId()); // toujours lie au compte en base
        assertThat(depose.getNomDeclarant()).isNull();

        String[] identite = {"Awa", "Ndoye", "761112233", "awa.ndoye@example.com"};
        for (String url : new String[]{"/admin/signalements/" + depose.getId(), "/admin/signalements",
                "/admin/signalements/export", "/admin/carte/donnees", "/admin/dashboard"}) {
            var resultat = mockMvc.perform(get(url).with(user(agent.getUsername()).roles("AGENT")))
                    .andExpect(status().isOk());
            for (String morceau : identite) {
                resultat.andExpect(content().string(not(containsString(morceau))));
            }
        }
        mockMvc.perform(get("/admin/signalements/" + depose.getId()).with(user(agent.getUsername()).roles("AGENT")))
                .andExpect(content().string(containsString("Citoyen anonyme")));

        // Le citoyen, lui, retrouve son signalement anonyme
        mockMvc.perform(get("/citoyen/mes-signalements").with(user("761112233").roles("CITOYEN")))
                .andExpect(content().string(containsString("Fuite d&#39;eau rue 12")));
    }

    @Test
    void depotNonAnonyme_agentVoitLesCoordonneesDuCompte() throws Exception {
        Signalement depose = deposer(awa, false, "Nid de poule avenue 5");

        mockMvc.perform(get("/admin/signalements/" + depose.getId()).with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("Awa Ndoye")))
                .andExpect(content().string(containsString("761112233")))
                .andExpect(content().string(not(containsString("Citoyen anonyme"))));
    }

    // ---------- Espace citoyen ----------

    @Test
    void accesRefuse_auSignalementDUnAutreCitoyen() throws Exception {
        Signalement deAwa = deposer(awa, false, "Signalement d'Awa");
        creerCitoyen("Modou", "Fall", "765556677", null);

        mockMvc.perform(get("/citoyen/mes-signalements/" + deAwa.getId()).with(user("765556677").roles("CITOYEN")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/signaler/confirmation").param("reference", deAwa.getReference())
                        .with(user("765556677").roles("CITOYEN")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/citoyen/mes-signalements").with(user("765556677").roles("CITOYEN")))
                .andExpect(content().string(not(containsString("Signalement d&#39;Awa"))));
    }

    @Test
    void ancienSignalementSansCompte_consultableParCodeDeSuivi_enLectureSeule() throws Exception {
        Signalement ancien = signalementRepository.save(Signalement.builder().titre("Ancien depot sans compte")
                .description("D").localisation("L").categorie(categorie).commune(pilote).anonyme(true)
                .reference("300001/2099").build());

        mockMvc.perform(get("/suivi").param("reference", ancien.getReference()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ancien depot sans compte")))
                .andExpect(content().string(not(containsString("method=\"post\""))));
    }

    @Test
    void profil_modifierTelephone_laSessionSuit() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(connexion("761112233", MOT_DE_PASSE).session(session))
                .andExpect(redirectedUrl("/citoyen/mes-signalements"));

        mockMvc.perform(post("/citoyen/profil").session(session).with(csrf())
                        .param("prenom", "Awa").param("nom", "Ndoye").param("telephone", "76 999 88 77")
                        .param("email", "awa.ndoye@example.com").param("communeId", pilote.getId().toString()))
                .andExpect(redirectedUrl("/citoyen/profil"));

        assertThat(citoyenRepository.findById(awa.getId()).orElseThrow().getTelephone()).isEqualTo("769998877");
        mockMvc.perform(get("/citoyen/mes-signalements").session(session)).andExpect(status().isOk());
    }

    @Test
    void profil_changerMotDePasse_exigeLAncien() throws Exception {
        mockMvc.perform(post("/citoyen/profil/mot-de-passe").with(user("761112233").roles("CITOYEN")).with(csrf())
                        .param("actuel", "mauvais").param("nouveau", "NouveauMdp456").param("confirmation", "NouveauMdp456"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Le mot de passe actuel est incorrect")));

        mockMvc.perform(post("/citoyen/profil/mot-de-passe").with(user("761112233").roles("CITOYEN")).with(csrf())
                        .param("actuel", MOT_DE_PASSE).param("nouveau", "NouveauMdp456").param("confirmation", "NouveauMdp456"))
                .andExpect(redirectedUrl("/citoyen/profil"));
        mockMvc.perform(connexion("761112233", "NouveauMdp456"))
                .andExpect(redirectedUrl("/citoyen/mes-signalements"));
    }

    @Test
    void suppressionDuCompte_signalementsConservesEtAnonymises() throws Exception {
        Signalement deAwa = deposer(awa, false, "A garder apres suppression");

        mockMvc.perform(post("/citoyen/profil/supprimer").with(user("761112233").roles("CITOYEN")).with(csrf())
                        .param("motDePasse", "mauvais"))
                .andExpect(redirectedUrl("/citoyen/profil"));
        assertThat(citoyenRepository.findById(awa.getId())).isPresent();

        mockMvc.perform(post("/citoyen/profil/supprimer").with(user("761112233").roles("CITOYEN")).with(csrf())
                        .param("motDePasse", MOT_DE_PASSE))
                .andExpect(redirectedUrl("/connexion?compteSupprime="));

        assertThat(citoyenRepository.findById(awa.getId())).isEmpty();
        Signalement conserve = signalementRepository.findById(deAwa.getId()).orElseThrow();
        assertThat(conserve.isAnonyme()).isTrue();
        assertThat(conserve.getCitoyen()).isNull();
        assertThat(conserve.getNomDeclarant()).isNull();
        assertThat(conserve.getTelephoneDeclarant()).isNull();
        assertThat(conserve.getEmailDeclarant()).isNull();
    }

    // ---------- Sessions separees citoyen / back-office ----------

    @Test
    void sessionsSeparees_seDeconnecterDUnEspaceNeDeconnectePasLAutre() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/admin/login").session(session).with(csrf())
                        .param("username", "admin").param("password", "TestPassword123!"))
                .andExpect(redirectedUrl("/admin/dashboard"));

        // Connecte au back-office seulement : l'espace citoyen reste ferme
        mockMvc.perform(get("/citoyen/mes-signalements").session(session))
                .andExpect(redirectedUrlPattern("**/connexion"));

        // Retour vers la page demandee avant la connexion (memorisee par Spring)
        mockMvc.perform(connexion("761112233", MOT_DE_PASSE).session(session))
                .andExpect(redirectedUrlPattern("**/citoyen/mes-signalements*"));
        mockMvc.perform(get("/citoyen/mes-signalements").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/admin/dashboard").session(session)).andExpect(status().isOk());

        mockMvc.perform(post("/deconnexion").session(session).with(csrf()))
                .andExpect(redirectedUrl("/connexion?deconnecte"));
        mockMvc.perform(get("/citoyen/mes-signalements").session(session))
                .andExpect(redirectedUrlPattern("**/connexion"));
        mockMvc.perform(get("/admin/dashboard").session(session)).andExpect(status().isOk());
    }

    // ---------- Outils ----------

    private Citoyen creerCitoyen(String prenom, String nom, String telephone, String email) {
        return citoyenRepository.save(Citoyen.builder().prenom(prenom).nom(nom).telephone(telephone).email(email)
                .motDePasse(passwordEncoder.encode(MOT_DE_PASSE)).commune(pilote).build());
    }

    private MockHttpServletRequestBuilder inscription(String telephone) {
        return post("/inscription").with(csrf())
                .param("prenom", "Fatou").param("nom", "Sarr").param("telephone", telephone)
                .param("motDePasse", MOT_DE_PASSE).param("confirmation", MOT_DE_PASSE)
                .param("communeId", pilote.getId().toString());
    }

    private MockHttpServletRequestBuilder connexion(String identifiant, String motDePasse) {
        return post("/connexion").with(csrf()).param("identifiant", identifiant).param("motDePasse", motDePasse);
    }

    private Signalement deposer(Citoyen citoyen, boolean anonyme, String titre) throws Exception {
        mockMvc.perform(post("/signaler").with(user(citoyen.getTelephone()).roles("CITOYEN")).with(csrf())
                        .param("titre", titre).param("description", "Constate ce matin.")
                        .param("localisation", "Thiaroye-sur-Mer, secteur 1")
                        .param("communeId", pilote.getId().toString())
                        .param("categorieId", categorie.getId().toString())
                        .param("anonyme", String.valueOf(anonyme)))
                .andExpect(redirectedUrlPattern("/signaler/confirmation?reference=*"));
        return signalementRepository.findByCitoyenIdOrderByDateCreationDesc(citoyen.getId()).get(0);
    }
}
