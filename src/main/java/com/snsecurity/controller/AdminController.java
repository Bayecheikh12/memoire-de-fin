package com.snsecurity.controller;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.snsecurity.dto.FiltreSignalement;
import com.snsecurity.dto.MarqueurCarte;
import com.snsecurity.exception.RegleMetierException;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.StatutSignalement;
import com.snsecurity.service.CategorieService;
import com.snsecurity.service.ExportService;
import com.snsecurity.service.Perimetre;
import com.snsecurity.service.PerimetreService;
import com.snsecurity.service.SignalementService;
import com.snsecurity.service.StatistiqueService;
import com.snsecurity.service.UtilisateurService;

import lombok.RequiredArgsConstructor;

// Toutes les routes /admin/** (sauf /admin/login) sont deja filtrees par
// SecurityConfig (ADMIN ou AGENT) avant meme d'atteindre ce controller.
// Le controle fin "cet agent a-t-il le droit de voir CE signalement ?"
// passe par le Perimetre, applique dans les services.
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin")
public class AdminController {

    private static final int TAILLE_PAGE = 15;
    private static final int NOMBRE_DERNIERS = 6;

    private final SignalementService signalementService;
    private final StatistiqueService statistiqueService;
    private final PerimetreService perimetreService;
    private final CategorieService categorieService;
    private final UtilisateurService utilisateurService;
    private final ExportService exportService;

    @GetMapping("/login")
    public String login() {
        return "admin/login";
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        Perimetre perimetre = perimetreService.pour(authentication);
        model.addAttribute("stats", statistiqueService.calculer(perimetre));
        model.addAttribute("derniers",
                signalementService.rechercher(new FiltreSignalement(), perimetre, 0, NOMBRE_DERNIERS).getContent());
        model.addAttribute("statuts", StatutSignalement.values());
        return "admin/dashboard";
    }

    @GetMapping("/signalements")
    public String liste(@ModelAttribute("filtre") FiltreSignalement filtre,
                        @RequestParam(defaultValue = "0") int page,
                        Authentication authentication,
                        Model model) {
        Perimetre perimetre = perimetreService.pour(authentication);
        model.addAttribute("page", signalementService.rechercher(filtre, perimetre, page, TAILLE_PAGE));
        ajouterListesDeFiltres(model, perimetre);
        return "admin/signalements";
    }

    @GetMapping("/signalements/export")
    public ResponseEntity<byte[]> export(@ModelAttribute FiltreSignalement filtre, Authentication authentication) {
        Perimetre perimetre = perimetreService.pour(authentication);
        byte[] contenu = exportService.versCsv(signalementService.lister(filtre, perimetre));
        String nomFichier = "signalements-" + LocalDate.now() + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nomFichier).build().toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(contenu);
    }

    @GetMapping("/signalements/{id}")
    public String detail(@PathVariable Long id, Authentication authentication, Model model) {
        Perimetre perimetre = perimetreService.pour(authentication);
        Signalement signalement = signalementService.trouverParId(id, perimetre);
        model.addAttribute("signalement", signalement);
        // Identite du declarant : uniquement via DeclarantVue ("Citoyen
        // anonyme" si le citoyen l'a demande), jamais via l'entite.
        model.addAttribute("declarant", SignalementService.declarant(signalement));
        model.addAttribute("historique", signalementService.historique(id));
        model.addAttribute("statuts", StatutSignalement.values());
        if (perimetre.toutVoir()) {
            model.addAttribute("agents", utilisateurService.listerActifs(perimetre.communeId()));
        }
        return "admin/detail";
    }

    @PostMapping("/signalements/{id}/statut")
    public String changerStatut(@PathVariable Long id,
                                @RequestParam StatutSignalement statut,
                                @RequestParam(required = false) String reponseAdmin,
                                Authentication authentication,
                                RedirectAttributes redirectAttributes) {
        try {
            signalementService.changerStatut(id, statut, reponseAdmin, perimetreService.pour(authentication),
                    authentication.getName());
            redirectAttributes.addFlashAttribute("succes", "Statut mis à jour. Le citoyen voit votre message sur la page de suivi.");
        } catch (RegleMetierException e) {
            // Message manquant : on revient sur le detail avec l'erreur, sans perdre la page.
            redirectAttributes.addFlashAttribute("erreur", e.getMessage());
        }
        return "redirect:/admin/signalements/" + id;
    }

    @PostMapping("/signalements/{id}/assigner")
    public String assigner(@PathVariable Long id,
                           @RequestParam(required = false) Long agentId,
                           Authentication authentication,
                           RedirectAttributes redirectAttributes) {
        signalementService.assigner(id, agentId, perimetreService.pour(authentication));
        redirectAttributes.addFlashAttribute("succes", agentId == null ? "Assignation retirée." : "Signalement assigné.");
        return "redirect:/admin/signalements/" + id;
    }

    @PostMapping("/signalements/{id}/prendre-en-charge")
    public String prendreEnCharge(@PathVariable Long id, Authentication authentication,
                                  RedirectAttributes redirectAttributes) {
        signalementService.prendreEnCharge(id, authentication.getName(), perimetreService.pour(authentication));
        redirectAttributes.addFlashAttribute("succes", "Vous êtes maintenant en charge de ce signalement.");
        return "redirect:/admin/signalements/" + id;
    }

    @GetMapping("/carte")
    public String carte(Authentication authentication, Model model) {
        ajouterListesDeFiltres(model, perimetreService.pour(authentication));
        return "admin/carte";
    }

    // Donnees de la carte, chargees en JSON par carte-admin.js.
    @GetMapping("/carte/donnees")
    @ResponseBody
    public List<MarqueurCarte> donneesCarte(@ModelAttribute FiltreSignalement filtre, Authentication authentication) {
        return signalementService.lister(filtre, perimetreService.pour(authentication)).stream()
                .filter(Signalement::isGeolocalise)
                .map(s -> new MarqueurCarte(s.getId(), s.getReference(), s.getTitre(), s.getCategorieAffichee(),
                        s.getStatut().name(), s.getStatut().getLibelle(), s.getStatut().getCouleur(),
                        s.getLatitude(), s.getLongitude()))
                .toList();
    }

    // Filtres limites aux categories de la commune du compte connecte.
    private void ajouterListesDeFiltres(Model model, Perimetre perimetre) {
        model.addAttribute("statuts", StatutSignalement.values());
        model.addAttribute("categories", categorieService.lister(perimetre.communeId()));
    }
}
