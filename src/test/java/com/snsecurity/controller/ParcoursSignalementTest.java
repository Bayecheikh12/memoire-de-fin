package com.snsecurity.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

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
import com.snsecurity.model.Signalement;
import com.snsecurity.repository.CategorieRepository;

// Parcours complet citoyen -> back-office sur la vraie configuration Spring
// (H2). @Transactional : chaque test est annule a la fin, la base reste propre.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ParcoursSignalementTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CategorieRepository categorieRepository;

    @Autowired
    private com.snsecurity.repository.CitoyenRepository citoyenRepository;

    @Autowired
    private com.snsecurity.repository.UtilisateurAdminRepository utilisateurAdminRepository;

    private static final String TELEPHONE = "760000099";

    // Le depot exige un compte : un citoyen de test est cree (et annule a la
    // fin du test, comme le reste, grace a @Transactional).
    @org.junit.jupiter.api.BeforeEach
    void creerCitoyen() {
        citoyenRepository.save(com.snsecurity.model.Citoyen.builder().prenom("Test").nom("Parcours")
                .telephone(TELEPHONE).motDePasse("hash")
                .commune(utilisateurAdminRepository.findByUsername("admin").orElseThrow().getCommune()).build());
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor citoyen() {
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .user(TELEPHONE).roles("CITOYEN");
    }

    private Long categorieAutreId() {
        return categorieRepository.findAllByOrderByNomAsc().stream()
                .filter(Categorie::isAutre).findFirst().orElseThrow().getId();
    }

    private Long categorieOrdinaireId() {
        return categorieRepository.findAllByOrderByNomAsc().stream()
                .filter(c -> !c.isAutre()).findFirst().orElseThrow().getId();
    }

    // Envoi anonyme, sans position ni photo, comme un citoyen presse.
    // Renvoie la reference lue dans la redirection vers la confirmation.
    private String envoyer(String titre, Long categorieId, String precision) throws Exception {
        MvcResult resultat = mockMvc.perform(post("/signaler").with(citoyen()).with(csrf())
                        .param("titre", titre)
                        .param("description", "Constate ce matin.")
                        .param("localisation", "Thiaroye-sur-Mer, secteur 3")
                        .param("categorieId", categorieId.toString())
                        .param("precisionCategorie", precision == null ? "" : precision)
                        .param("anonyme", "true"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String url = resultat.getResponse().getRedirectedUrl();
        assertThat(url).startsWith("/signaler/confirmation?reference=");
        return java.net.URLDecoder.decode(url.substring(url.indexOf('=') + 1), java.nio.charset.StandardCharsets.UTF_8);
    }

    @Test
    void deuxSignalementsDeLaMemeAnnee_sontNumerotesALaSuite() throws Exception {
        int annee = LocalDate.now().getYear();
        String premier = envoyer("Premier", categorieOrdinaireId(), null);
        String second = envoyer("Second", categorieOrdinaireId(), null);

        assertThat(premier).matches("\\d{3,}/" + annee);
        int numeroPremier = Integer.parseInt(premier.substring(0, premier.indexOf('/')));
        assertThat(second).isEqualTo(String.format("%03d/%d", numeroPremier + 1, annee));

        // La page de confirmation et le suivi retrouvent la reference, meme
        // saisie sans les zeros ("1/2026" pour "001/2026").
        mockMvc.perform(get("/signaler/confirmation").with(citoyen()).param("reference", premier))
                .andExpect(status().isOk());
        mockMvc.perform(get("/suivi").param("reference", numeroPremier + "/" + annee))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("signalement"));
        mockMvc.perform(get("/suivi").param("reference", "999999/1999"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("introuvable", true));
    }

    @Test
    void categorieAutreSansPrecision_afficheUneErreurDeFormulaire() throws Exception {
        mockMvc.perform(post("/signaler").with(citoyen()).with(csrf())
                        .param("titre", "Probleme divers")
                        .param("description", "Description")
                        .param("localisation", "Thiaroye-sur-Mer, secteur 1")
                        .param("categorieId", categorieAutreId().toString())
                        .param("anonyme", "true"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("signalement", "precisionCategorie"));
    }

    @Test
    void ladmin_voitEnPremierLeSignalementQuiVientDEtreEnvoye() throws Exception {
        // Le cas le plus facile a rater : "Autre", anonyme, sans position, Nouveau, non assigne
        String reference = envoyer("Arbre tombe sur la voie", categorieAutreId(), "Espaces verts");

        MvcResult liste = mockMvc.perform(get("/admin/signalements").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn();
        @SuppressWarnings("unchecked")
        Page<Signalement> page = (Page<Signalement>) liste.getModelAndView().getModel().get("page");
        assertThat(page.getContent().get(0).getReference()).isEqualTo(reference);
        assertThat(page.getContent().get(0).getCategorieAffichee()).isEqualTo("Autre : Espaces verts");

        MvcResult tableau = mockMvc.perform(get("/admin/dashboard").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn();
        @SuppressWarnings("unchecked")
        List<Signalement> derniers = (List<Signalement>) tableau.getModelAndView().getModel().get("derniers");
        assertThat(derniers.get(0).getReference()).isEqualTo(reference);
    }
}
