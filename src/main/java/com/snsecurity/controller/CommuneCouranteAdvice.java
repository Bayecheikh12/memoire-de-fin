package com.snsecurity.controller;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.snsecurity.model.Commune;
import com.snsecurity.model.Role;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.repository.UtilisateurAdminRepository;

import lombok.RequiredArgsConstructor;

// Met a disposition de tous les templates le nom de la commune du compte
// du back-office connecte ("Mairie de ..." dans le menu et les en-tetes).
// Null pour les visiteurs, les citoyens et le super-administrateur : les
// templates retombent alors sur la commune pilote (app.commune.nom).
@ControllerAdvice
@RequiredArgsConstructor
public class CommuneCouranteAdvice {

    private final UtilisateurAdminRepository utilisateurAdminRepository;

    @ModelAttribute("communeCourante")
    public String communeCourante(Authentication authentication) {
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken
                || !estDuBackOfficeDeCommune(authentication)) {
            return null;
        }
        return utilisateurAdminRepository.findByUsername(authentication.getName())
                .map(UtilisateurAdmin::getCommune)
                .map(Commune::getNom)
                .orElse(null);
    }

    private boolean estDuBackOfficeDeCommune(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> a.equals(Role.ADMIN.getAuthority()) || a.equals(Role.AGENT.getAuthority()));
    }
}
