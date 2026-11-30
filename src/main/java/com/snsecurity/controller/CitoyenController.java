package com.snsecurity.controller;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.snsecurity.config.SecurityConfig;
import com.snsecurity.dto.InscriptionCitoyenForm;
import com.snsecurity.dto.MotDePasseForm;
import com.snsecurity.dto.ProfilCitoyenForm;
import com.snsecurity.exception.RegleMetierException;
import com.snsecurity.model.Citoyen;
import com.snsecurity.model.Signalement;
import com.snsecurity.service.CitoyenService;
import com.snsecurity.service.CommuneService;
import com.snsecurity.service.SignalementService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// Compte citoyen. /inscription et /connexion sont publics ; /citoyen/** exige
// ROLE_CITOYEN (chaine "citoyen" de SecurityConfig). Le traitement du
// formulaire de connexion (POST /connexion) est fait par Spring Security.
// Chaque page de l'espace lit le citoyen depuis la session authentifiee,
// jamais depuis un identifiant envoye par le navigateur.
@Controller
@RequiredArgsConstructor
public class CitoyenController {

    private final CitoyenService citoyenService;
    private final CommuneService communeService;
    private final SignalementService signalementService;

    // ---------- Inscription et connexion ----------

    @GetMapping("/connexion")
    public String connexion(HttpServletRequest requete, HttpServletResponse reponse, Model model) {
        // Visiteur renvoye ici en voulant deposer un signalement : on lui
        // explique pourquoi (la page demandee est memorisee par Spring Security).
        var demande = new org.springframework.security.web.savedrequest.HttpSessionRequestCache()
                .getRequest(requete, reponse);
        model.addAttribute("depotDemande", demande != null && demande.getRedirectUrl().contains("/signaler")
                && requete.getParameterMap().isEmpty());
        return "citoyen/connexion";
    }

    @GetMapping("/inscription")
    public String inscription(Model model) {
        model.addAttribute("form", new InscriptionCitoyenForm());
        return formulaireInscription(model);
    }

    @PostMapping("/inscription")
    public String inscrire(@Valid @ModelAttribute("form") InscriptionCitoyenForm form, BindingResult bindingResult,
                           Model model, RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return formulaireInscription(model);
        }
        try {
            citoyenService.inscrire(form);
        } catch (RegleMetierException e) {
            bindingResult.reject("regle", e.getMessage());
            return formulaireInscription(model);
        }
        redirectAttributes.addAttribute("inscrit", "");
        return "redirect:/connexion";
    }

    // Anciennes adresses (avant le passage a /inscription et /connexion)
    @GetMapping("/citoyen/inscription")
    public String ancienneInscription() {
        return "redirect:/inscription";
    }

    @GetMapping("/citoyen/connexion")
    public String ancienneConnexion() {
        return "redirect:/connexion";
    }

    // ---------- Mes signalements ----------

    @GetMapping("/citoyen")
    public String espace() {
        return "redirect:/citoyen/mes-signalements";
    }

    @GetMapping("/citoyen/mes-signalements")
    public String mesSignalements(Authentication authentication, Model model) {
        Citoyen citoyen = citoyenConnecte(authentication);
        model.addAttribute("citoyen", citoyen);
        model.addAttribute("signalements", signalementService.signalementsDuCitoyen(citoyen.getId()));
        return "citoyen/mes-signalements";
    }

    // Suivi detaille d'un de SES signalements (404 pour celui d'un autre).
    @GetMapping("/citoyen/mes-signalements/{id}")
    public String monSignalement(@PathVariable Long id, Authentication authentication, Model model) {
        Citoyen citoyen = citoyenConnecte(authentication);
        Signalement signalement = signalementService.signalementDuCitoyen(id, citoyen.getId());
        model.addAttribute("signalement", signalement);
        model.addAttribute("historique", signalementService.historique(signalement.getId()));
        return "citoyen/mon-signalement";
    }

    // ---------- Mon profil ----------

    @GetMapping("/citoyen/profil")
    public String profil(Authentication authentication, Model model) {
        Citoyen citoyen = citoyenConnecte(authentication);
        model.addAttribute("form", citoyenService.versFormulaire(citoyen));
        model.addAttribute("motDePasseForm", new MotDePasseForm());
        return pageProfil(model, citoyen);
    }

    @PostMapping("/citoyen/profil")
    public String modifierProfil(@Valid @ModelAttribute("form") ProfilCitoyenForm form, BindingResult bindingResult,
                                 Authentication authentication, Model model,
                                 HttpServletRequest requete, HttpServletResponse reponse,
                                 RedirectAttributes redirectAttributes) {
        Citoyen citoyen = citoyenConnecte(authentication);
        if (!bindingResult.hasErrors()) {
            try {
                Citoyen modifie = citoyenService.modifierProfil(citoyen.getId(), form);
                // Le telephone est le nom d'utilisateur de la session : s'il a
                // change, la session est mise a jour (sinon le citoyen serait
                // "perdu" a la page suivante).
                if (!modifie.getTelephone().equals(authentication.getName())) {
                    mettreAJourSession(authentication, modifie.getTelephone(), requete, reponse);
                }
                redirectAttributes.addFlashAttribute("succes", "Vos informations ont été mises à jour.");
                return "redirect:/citoyen/profil";
            } catch (RegleMetierException e) {
                bindingResult.reject("regle", e.getMessage());
            }
        }
        model.addAttribute("motDePasseForm", new MotDePasseForm());
        return pageProfil(model, citoyen);
    }

    @PostMapping("/citoyen/profil/mot-de-passe")
    public String changerMotDePasse(@Valid @ModelAttribute("motDePasseForm") MotDePasseForm form,
                                    BindingResult bindingResult, Authentication authentication, Model model,
                                    RedirectAttributes redirectAttributes) {
        Citoyen citoyen = citoyenConnecte(authentication);
        if (!bindingResult.hasErrors()) {
            try {
                citoyenService.changerMotDePasse(citoyen.getId(), form);
                redirectAttributes.addFlashAttribute("succes", "Votre mot de passe a été changé.");
                return "redirect:/citoyen/profil";
            } catch (RegleMetierException e) {
                bindingResult.reject("regle", e.getMessage());
            }
        }
        model.addAttribute("form", citoyenService.versFormulaire(citoyen));
        return pageProfil(model, citoyen);
    }

    // Droit a l'effacement : compte supprime, signalements conserves mais
    // rendus anonymes, puis deconnexion.
    @PostMapping("/citoyen/profil/supprimer")
    public String supprimerCompte(@RequestParam(required = false) String motDePasse, Authentication authentication,
                                  HttpServletRequest requete, HttpServletResponse reponse,
                                  RedirectAttributes redirectAttributes) {
        Citoyen citoyen = citoyenConnecte(authentication);
        try {
            citoyenService.supprimerCompte(citoyen.getId(), motDePasse);
        } catch (RegleMetierException e) {
            redirectAttributes.addFlashAttribute("erreurSuppression", e.getMessage());
            return "redirect:/citoyen/profil";
        }
        SecurityContextHolder.clearContext();
        SecurityConfig.depotContexteCitoyen().saveContext(SecurityContextHolder.createEmptyContext(), requete, reponse);
        redirectAttributes.addAttribute("compteSupprime", "");
        return "redirect:/connexion";
    }

    private Citoyen citoyenConnecte(Authentication authentication) {
        return citoyenService.trouverParTelephone(authentication.getName());
    }

    private void mettreAJourSession(Authentication ancienne, String nouveauTelephone,
                                    HttpServletRequest requete, HttpServletResponse reponse) {
        Authentication nouvelle = UsernamePasswordAuthenticationToken.authenticated(
                nouveauTelephone, null, ancienne.getAuthorities());
        SecurityContext contexte = SecurityContextHolder.createEmptyContext();
        contexte.setAuthentication(nouvelle);
        SecurityContextHolder.setContext(contexte);
        SecurityConfig.depotContexteCitoyen().saveContext(contexte, requete, reponse);
    }

    private String pageProfil(Model model, Citoyen citoyen) {
        model.addAttribute("citoyen", citoyen);
        model.addAttribute("communes", communeService.listerActives());
        return "citoyen/profil";
    }

    private String formulaireInscription(Model model) {
        model.addAttribute("communes", communeService.listerActives());
        return "citoyen/inscription";
    }
}
