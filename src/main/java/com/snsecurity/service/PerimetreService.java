package com.snsecurity.service;

import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.snsecurity.exception.AccesRefuseException;
import com.snsecurity.model.Categorie;
import com.snsecurity.model.Commune;
import com.snsecurity.model.Role;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.repository.CategorieRepository;
import com.snsecurity.repository.UtilisateurAdminRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PerimetreService {

    private final UtilisateurAdminRepository utilisateurAdminRepository;
    private final CategorieRepository categorieRepository;

    // Recalcule a chaque requete (et non mis en cache dans la session) : si
    // l'admin retire une categorie a un agent, l'effet est immediat. La
    // commune est toujours lue en base, jamais prise dans la requete HTTP.
    public Perimetre pour(Authentication authentication) {
        UtilisateurAdmin utilisateur = utilisateurConnecte(authentication);
        if (utilisateur.getRole() == Role.SUPER_ADMIN) {
            return Perimetre.global();
        }
        Long communeId = communeObligatoire(utilisateur).getId();
        if (utilisateur.getRole() == Role.ADMIN) {
            return Perimetre.commune(communeId);
        }
        Set<Long> categorieIds = utilisateur.getCategories().stream()
                .map(Categorie::getId)
                .collect(Collectors.toSet());
        Long categorieAutreId = categorieRepository.findByCommuneIdAndNom(communeId, Categorie.NOM_AUTRE)
                .map(Categorie::getId).orElse(null);
        return Perimetre.agent(communeId, utilisateur.getId(), categorieIds, categorieAutreId);
    }

    public UtilisateurAdmin utilisateurConnecte(Authentication authentication) {
        return utilisateurAdminRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new AccesRefuseException("Compte introuvable"));
    }

    // Commune de l'administrateur ou de l'agent connecte.
    public Commune communeDe(Authentication authentication) {
        return communeObligatoire(utilisateurConnecte(authentication));
    }

    private Commune communeObligatoire(UtilisateurAdmin utilisateur) {
        if (utilisateur.getCommune() == null) {
            throw new AccesRefuseException("Ce compte n'est rattache a aucune commune.");
        }
        return utilisateur.getCommune();
    }
}
