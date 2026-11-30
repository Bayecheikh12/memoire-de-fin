package com.snsecurity.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StringUtils;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.snsecurity.dto.SignalementDTO;
import com.snsecurity.exception.ResourceNotFoundException;
import com.snsecurity.model.Categorie;
import com.snsecurity.model.Citoyen;
import com.snsecurity.model.Role;
import com.snsecurity.model.Signalement;
import com.snsecurity.repository.CategorieRepository;
import com.snsecurity.repository.SignalementRepository.CategorieStat;
import com.snsecurity.service.CategorieService;
import com.snsecurity.service.CitoyenService;
import com.snsecurity.service.CommuneService;
import com.snsecurity.service.Perimetre;
import com.snsecurity.service.SignalementService;
import com.snsecurity.service.StatistiqueService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Controller
@RequiredArgsConstructor
public class SignalementController {

    private final SignalementService signalementService;
    private final CategorieService categorieService;
    private final CategorieRepository categorieRepository;
    private final StatistiqueService statistiqueService;
    private final CommuneService communeService;
    private final CitoyenService citoyenService;

    @GetMapping("/")
    public String accueil(Model model) {
        // Chaque commune a ses propres categories : l'accueil les regroupe
        // par nom (une seule tuile "Insalubrite" pour toutes les communes)
        // et additionne leurs compteurs.
        Map<Long, Long> compteursParId = signalementService.compterParCategorie().stream()
                .collect(Collectors.toMap(CategorieStat::getCategorieId, CategorieStat::getTotal));
        Map<String, Categorie> parNom = new LinkedHashMap<>();
        Map<Long, Long> compteurs = new LinkedHashMap<>();
        for (Categorie c : categorieService.listerCommunesActives()) {
            Categorie representant = parNom.computeIfAbsent(c.getNom().toLowerCase(), k -> c);
            compteurs.merge(representant.getId(), compteursParId.getOrDefault(c.getId(), 0L), Long::sum);
        }
        model.addAttribute("categories", new ArrayList<>(parNom.values()));
        model.addAttribute("compteurs", compteurs);
        // Chiffres globaux et anonymes (aucune donnee individuelle) : ils
        // montrent aux citoyens que leurs signalements sont bien traites.
        model.addAttribute("stats", statistiqueService.calculer(Perimetre.global()));
        return "citoyen/accueil";
    }

    // /signaler/** exige ROLE_CITOYEN (SecurityConfig) : un visiteur non
    // connecte est redirige vers /connexion, puis ramene ici.
    @GetMapping("/signaler")
    public String formulaire(Authentication authentication, Model model) {
        Citoyen citoyen = citoyenConnecte(authentication);
        if (!model.containsAttribute("signalement")) {
            SignalementDTO dto = new SignalementDTO();
            // Commune du compte pre-selectionnee (modifiable).
            dto.setCommuneId(citoyen.getCommune().getId());
            model.addAttribute("signalement", dto);
        }
        ajouterDonneesFormulaire(model, citoyen);
        return "citoyen/formulaire";
    }

    @PostMapping("/signaler")
    public String soumettre(@Valid @ModelAttribute("signalement") SignalementDTO dto,
                             BindingResult bindingResult,
                             Authentication authentication,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        Citoyen citoyen = citoyenConnecte(authentication);
        validerPrecisionCategorie(dto, bindingResult);
        validerCommune(dto, bindingResult);
        if (bindingResult.hasErrors()) {
            ajouterDonneesFormulaire(model, citoyen);
            return "citoyen/formulaire";
        }
        // Le compte est pris dans la session authentifiee, jamais dans le
        // formulaire : impossible de deposer au nom d'un autre citoyen.
        Signalement enregistre = signalementService.creer(dto, citoyen);
        // La reference contient un "/" (001/2026) : elle passe en parametre
        // de requete, encode par Spring, et jamais dans le chemin de l'URL.
        redirectAttributes.addAttribute("reference", enregistre.getReference());
        return "redirect:/signaler/confirmation";
    }

    // Uniquement pour l'auteur du signalement (404 sinon).
    @GetMapping("/signaler/confirmation")
    public String confirmation(@RequestParam String reference, Authentication authentication, Model model) {
        Citoyen citoyen = citoyenConnecte(authentication);
        Signalement signalement = signalementService.signalementDuCitoyenParReference(reference, citoyen.getId());
        model.addAttribute("signalement", signalement);
        return "citoyen/confirmation";
    }

    @GetMapping("/suivi")
    public String suivi(@RequestParam(required = false) String reference, Model model) {
        if (StringUtils.hasText(reference)) {
            // "42/2026", " 042 / 2026 " et "042/2026" designent la meme reference
            String referenceNormalisee = SignalementService.normaliserReference(reference);
            model.addAttribute("referenceSaisie", referenceNormalisee);
            signalementService.trouverParReference(referenceNormalisee)
                    .ifPresentOrElse(
                            s -> {
                                model.addAttribute("signalement", s);
                                model.addAttribute("historique", signalementService.historique(s.getId()));
                            },
                            () -> model.addAttribute("introuvable", true));
        }
        return "citoyen/suivi";
    }

    // Citoyen connecte (ROLE_CITOYEN), ou null si personne n'est connecte
    // cote citoyen (le contexte du back-office est range a part).
    private Citoyen citoyenConnecte(Authentication authentication) {
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        boolean citoyen = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(Role.AUTORITE_CITOYEN::equals);
        return citoyen ? citoyenService.trouverParTelephone(authentication.getName()) : null;
    }

    // Champs declarant masques dans les templates citoyen/confirmation et
    // citoyen/suivi : meme avec une reference valide, on ne reaffiche jamais
    // le nom/email/telephone. Ca limite ce qu'une reference devinee ou
    // partagee par erreur peut reveler.
    private void ajouterDonneesFormulaire(Model model, Citoyen citoyen) {
        // "Autre" toujours en dernier dans chaque commune
        List<Categorie> categories = categorieService.listerCommunesActives();
        model.addAttribute("categories", categories);
        model.addAttribute("communes", communeService.listerActives());
        model.addAttribute("citoyenConnecte", citoyen);
    }

    // Categorie "Autre" : le citoyen doit preciser le type de probleme.
    private void validerPrecisionCategorie(SignalementDTO dto, BindingResult bindingResult) {
        if (dto.getCategorieId() == null || StringUtils.hasText(dto.getPrecisionCategorie())) {
            return;
        }
        boolean autre = categorieRepository.findById(dto.getCategorieId())
                .map(Categorie::isAutre)
                .orElse(false);
        if (autre) {
            bindingResult.rejectValue("precisionCategorie", "requis",
                    "Précisez le type de problème");
        }
    }

    // La categorie doit appartenir a la commune choisie (si une commune est
    // choisie) et cette commune doit recevoir des signalements.
    private void validerCommune(SignalementDTO dto, BindingResult bindingResult) {
        if (dto.getCategorieId() == null) {
            return;
        }
        categorieRepository.findById(dto.getCategorieId()).ifPresent(categorie -> {
            boolean communeOk = categorie.getCommune() != null && categorie.getCommune().isActif()
                    && (dto.getCommuneId() == null || dto.getCommuneId().equals(categorie.getCommune().getId()));
            if (!communeOk) {
                bindingResult.rejectValue("categorieId", "commune",
                        "Choisissez une catégorie de la commune sélectionnée");
            }
        });
    }
}
