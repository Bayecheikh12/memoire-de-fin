package com.snsecurity.controller;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.snsecurity.dto.CategorieForm;
import com.snsecurity.exception.RegleMetierException;
import com.snsecurity.repository.SignalementRepository.CategorieStat;
import com.snsecurity.service.CategorieService;
import com.snsecurity.service.PerimetreService;
import com.snsecurity.service.SignalementService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// Reserve a ROLE_ADMIN par SecurityConfig (/admin/categories/**). Chaque
// action est limitee aux categories de la commune de l'administrateur.
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin/categories")
public class AdminCategorieController {

    // Icones proposees dans le formulaire (Bootstrap Icons)
    private static final List<String> ICONES = List.of(
            "bi-exclamation-circle", "bi-trash", "bi-cone-striped", "bi-shield-exclamation", "bi-bus-front",
            "bi-droplet", "bi-lightning-charge", "bi-tree", "bi-building", "bi-water", "bi-lightbulb",
            "bi-signpost-split", "bi-volume-up", "bi-heart-pulse", "bi-house-door", "bi-recycle");

    private final CategorieService categorieService;
    private final SignalementService signalementService;
    private final PerimetreService perimetreService;

    @GetMapping
    public String liste(Authentication authentication, Model model) {
        Long communeId = communeId(authentication);
        // Les identifiants de categorie sont propres a une commune : le
        // compteur global par categorie ne melange donc pas les communes.
        Map<Long, Long> compteurs = signalementService.compterParCategorie().stream()
                .collect(Collectors.toMap(CategorieStat::getCategorieId, CategorieStat::getTotal));
        model.addAttribute("categories", categorieService.lister(communeId));
        model.addAttribute("compteurs", compteurs);
        return "admin/categories";
    }

    @GetMapping("/nouvelle")
    public String nouvelle(Model model) {
        model.addAttribute("form", new CategorieForm());
        return afficherFormulaire(model, null);
    }

    @PostMapping("/nouvelle")
    public String creer(@Valid @ModelAttribute("form") CategorieForm form, BindingResult bindingResult,
                        Authentication authentication, Model model, RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return afficherFormulaire(model, null);
        }
        try {
            categorieService.creer(form, perimetreService.communeDe(authentication));
        } catch (RegleMetierException e) {
            bindingResult.rejectValue("nom", "doublon", e.getMessage());
            return afficherFormulaire(model, null);
        }
        redirectAttributes.addFlashAttribute("succes", "Catégorie créée.");
        return "redirect:/admin/categories";
    }

    @GetMapping("/{id}/modifier")
    public String modifier(@PathVariable Long id, Authentication authentication, Model model) {
        model.addAttribute("form", categorieService.versFormulaire(categorieService.trouver(id, communeId(authentication))));
        return afficherFormulaire(model, id);
    }

    @PostMapping("/{id}/modifier")
    public String enregistrer(@PathVariable Long id, @Valid @ModelAttribute("form") CategorieForm form,
                              BindingResult bindingResult, Authentication authentication,
                              Model model, RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return afficherFormulaire(model, id);
        }
        try {
            categorieService.modifier(id, form, communeId(authentication));
        } catch (RegleMetierException e) {
            bindingResult.rejectValue("nom", "doublon", e.getMessage());
            return afficherFormulaire(model, id);
        }
        redirectAttributes.addFlashAttribute("succes", "Catégorie mise à jour.");
        return "redirect:/admin/categories";
    }

    @PostMapping("/{id}/supprimer")
    public String supprimer(@PathVariable Long id, Authentication authentication, RedirectAttributes redirectAttributes) {
        try {
            categorieService.supprimer(id, communeId(authentication));
            redirectAttributes.addFlashAttribute("succes", "Catégorie supprimée.");
        } catch (RegleMetierException e) {
            redirectAttributes.addFlashAttribute("erreur", e.getMessage());
        }
        return "redirect:/admin/categories";
    }

    private Long communeId(Authentication authentication) {
        return perimetreService.communeDe(authentication).getId();
    }

    private String afficherFormulaire(Model model, Long id) {
        model.addAttribute("categorieId", id);
        model.addAttribute("icones", ICONES);
        return "admin/categorie-form";
    }
}
