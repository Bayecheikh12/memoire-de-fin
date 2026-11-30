package com.snsecurity.controller;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StringUtils;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.snsecurity.dto.UtilisateurForm;
import com.snsecurity.exception.RegleMetierException;
import com.snsecurity.model.Role;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.service.CategorieService;
import com.snsecurity.service.PerimetreService;
import com.snsecurity.service.UtilisateurService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// Reserve a ROLE_ADMIN par SecurityConfig (/admin/utilisateurs/**). Chaque
// action est limitee aux comptes de la commune de l'administrateur.
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/utilisateurs")
public class AdminUtilisateurController {

    static final int LONGUEUR_MIN_MOT_DE_PASSE = 8;

    private final UtilisateurService utilisateurService;
    private final CategorieService categorieService;
    private final PerimetreService perimetreService;

    @GetMapping
    public String liste(Authentication authentication, Model model) {
        model.addAttribute("utilisateurs", utilisateurService.lister(communeId(authentication)));
        return "admin/utilisateurs";
    }

    @GetMapping("/nouveau")
    public String nouveau(Authentication authentication, Model model) {
        model.addAttribute("form", new UtilisateurForm());
        return afficherFormulaire(model, null, communeId(authentication));
    }

    @PostMapping("/nouveau")
    public String creer(@Valid @ModelAttribute("form") UtilisateurForm form, BindingResult bindingResult,
                        Authentication authentication, Model model, RedirectAttributes redirectAttributes) {
        Long communeId = communeId(authentication);
        validerMotDePasse(form, bindingResult, true);
        if (bindingResult.hasErrors()) {
            return afficherFormulaire(model, null, communeId);
        }
        try {
            utilisateurService.creer(form, perimetreService.communeDe(authentication));
        } catch (RegleMetierException e) {
            bindingResult.reject("regle", e.getMessage());
            return afficherFormulaire(model, null, communeId);
        }
        redirectAttributes.addFlashAttribute("succes", "Compte « " + form.getUsername() + " » créé.");
        return "redirect:/admin/utilisateurs";
    }

    @GetMapping("/{id}/modifier")
    public String modifier(@PathVariable Long id, Authentication authentication, Model model) {
        Long communeId = communeId(authentication);
        model.addAttribute("form", utilisateurService.versFormulaire(utilisateurService.trouver(id, communeId)));
        return afficherFormulaire(model, id, communeId);
    }

    @PostMapping("/{id}/modifier")
    public String enregistrer(@PathVariable Long id, @Valid @ModelAttribute("form") UtilisateurForm form,
                              BindingResult bindingResult, Authentication authentication,
                              Model model, RedirectAttributes redirectAttributes) {
        // L'identifiant n'est pas modifiable : le champ est en lecture seule
        // dans le formulaire, et le service ignore de toute facon sa valeur.
        Long communeId = communeId(authentication);
        UtilisateurAdmin existant = utilisateurService.trouver(id, communeId);
        validerMotDePasse(form, bindingResult, false);
        if (bindingResult.hasErrors()) {
            return afficherFormulaire(model, id, communeId);
        }
        try {
            utilisateurService.modifier(id, form, authentication.getName(), communeId);
        } catch (RegleMetierException e) {
            bindingResult.reject("regle", e.getMessage());
            return afficherFormulaire(model, id, communeId);
        }
        redirectAttributes.addFlashAttribute("succes", "Compte « " + existant.getUsername() + " » mis à jour.");
        return "redirect:/admin/utilisateurs";
    }

    @PostMapping("/{id}/basculer-actif")
    public String basculerActif(@PathVariable Long id, Authentication authentication,
                                RedirectAttributes redirectAttributes) {
        try {
            UtilisateurAdmin utilisateur = utilisateurService.basculerActif(id, authentication.getName(),
                    communeId(authentication));
            redirectAttributes.addFlashAttribute("succes", "Compte « " + utilisateur.getUsername() + " » "
                    + (utilisateur.isActif() ? "réactivé." : "désactivé."));
        } catch (RegleMetierException e) {
            redirectAttributes.addFlashAttribute("erreur", e.getMessage());
        }
        return "redirect:/admin/utilisateurs";
    }

    static void validerMotDePasse(UtilisateurForm form, BindingResult bindingResult, boolean obligatoire) {
        String motDePasse = form.getMotDePasse();
        if (!StringUtils.hasText(motDePasse)) {
            if (obligatoire) {
                bindingResult.rejectValue("motDePasse", "requis", "Le mot de passe est obligatoire");
            }
            return;
        }
        if (motDePasse.length() < LONGUEUR_MIN_MOT_DE_PASSE) {
            bindingResult.rejectValue("motDePasse", "court",
                    "Le mot de passe doit contenir au moins " + LONGUEUR_MIN_MOT_DE_PASSE + " caracteres");
        }
    }

    private Long communeId(Authentication authentication) {
        return perimetreService.communeDe(authentication).getId();
    }

    private String afficherFormulaire(Model model, Long id, Long communeId) {
        model.addAttribute("utilisateurId", id);
        // Jamais SUPER_ADMIN : un administrateur de commune ne peut creer que
        // des administrateurs et des agents de sa commune.
        model.addAttribute("roles", Role.ROLES_COMMUNE);
        model.addAttribute("categories", categorieService.lister(communeId));
        return "admin/utilisateur-form";
    }
}
