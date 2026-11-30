package com.snsecurity.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.snsecurity.dto.CommuneForm;
import com.snsecurity.dto.UtilisateurForm;
import com.snsecurity.exception.RegleMetierException;
import com.snsecurity.model.Commune;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.service.CommuneService;
import com.snsecurity.service.Perimetre;
import com.snsecurity.service.StatistiqueService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// Espace du super-administrateur. Reserve a ROLE_SUPER_ADMIN par
// SecurityConfig (/super-admin/**).
@Controller
@RequiredArgsConstructor
@RequestMapping("/super-admin")
public class SuperAdminController {

    private final CommuneService communeService;
    private final StatistiqueService statistiqueService;

    // Statistiques globales : toutes communes confondues + une ligne par commune.
    @GetMapping
    public String tableauDeBord(Model model) {
        model.addAttribute("stats", statistiqueService.calculer(Perimetre.global()));
        model.addAttribute("lignes", communeService.statistiquesParCommune());
        return "super-admin/tableau-de-bord";
    }

    @GetMapping("/communes")
    public String communes(Model model) {
        model.addAttribute("lignes", communeService.statistiquesParCommune());
        return "super-admin/communes";
    }

    @GetMapping("/communes/nouvelle")
    public String nouvelleCommune(Model model) {
        model.addAttribute("form", new CommuneForm());
        return formulaireCommune(model, null);
    }

    @PostMapping("/communes/nouvelle")
    public String creerCommune(@Valid @ModelAttribute("form") CommuneForm form, BindingResult bindingResult,
                               Model model, RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return formulaireCommune(model, null);
        }
        Commune commune;
        try {
            commune = communeService.creer(form);
        } catch (RegleMetierException e) {
            bindingResult.reject("regle", e.getMessage());
            return formulaireCommune(model, null);
        }
        redirectAttributes.addFlashAttribute("succes", "Commune « " + commune.getNom()
                + " » créée avec ses catégories par défaut. Créez maintenant son administrateur.");
        return "redirect:/super-admin/communes/" + commune.getId() + "/administrateur";
    }

    @GetMapping("/communes/{id}/modifier")
    public String modifierCommune(@PathVariable Long id, Model model) {
        model.addAttribute("form", communeService.versFormulaire(communeService.trouver(id)));
        return formulaireCommune(model, id);
    }

    @PostMapping("/communes/{id}/modifier")
    public String enregistrerCommune(@PathVariable Long id, @Valid @ModelAttribute("form") CommuneForm form,
                                     BindingResult bindingResult, Model model, RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return formulaireCommune(model, id);
        }
        try {
            communeService.modifier(id, form);
        } catch (RegleMetierException e) {
            bindingResult.reject("regle", e.getMessage());
            return formulaireCommune(model, id);
        }
        redirectAttributes.addFlashAttribute("succes", "Commune mise à jour.");
        return "redirect:/super-admin/communes";
    }

    @PostMapping("/communes/{id}/basculer-actif")
    public String basculerActif(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        Commune commune = communeService.basculerActif(id);
        redirectAttributes.addFlashAttribute("succes", "Commune « " + commune.getNom() + " » "
                + (commune.isActif() ? "activée." : "désactivée : elle ne reçoit plus de signalements et ses comptes ne peuvent plus se connecter."));
        return "redirect:/super-admin/communes";
    }

    @GetMapping("/communes/{id}/administrateur")
    public String nouvelAdministrateur(@PathVariable Long id, Model model) {
        model.addAttribute("form", new UtilisateurForm());
        return formulaireAdministrateur(model, id);
    }

    @PostMapping("/communes/{id}/administrateur")
    public String creerAdministrateur(@PathVariable Long id, @Valid @ModelAttribute("form") UtilisateurForm form,
                                      BindingResult bindingResult, Model model, RedirectAttributes redirectAttributes) {
        AdminUtilisateurController.validerMotDePasse(form, bindingResult, true);
        if (bindingResult.hasErrors()) {
            return formulaireAdministrateur(model, id);
        }
        UtilisateurAdmin admin;
        try {
            admin = communeService.creerAdministrateur(id, form);
        } catch (RegleMetierException e) {
            bindingResult.reject("regle", e.getMessage());
            return formulaireAdministrateur(model, id);
        }
        redirectAttributes.addFlashAttribute("succes", "Administrateur « " + admin.getUsername() + " » créé pour "
                + admin.getCommune().getNom() + ".");
        return "redirect:/super-admin/communes";
    }

    private String formulaireCommune(Model model, Long id) {
        model.addAttribute("communeId", id);
        return "super-admin/commune-form";
    }

    private String formulaireAdministrateur(Model model, Long communeId) {
        model.addAttribute("commune", communeService.trouver(communeId));
        model.addAttribute("administrateurs", communeService.administrateurs(communeId));
        return "super-admin/administrateur-form";
    }
}
