package com.snsecurity.service;

import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.snsecurity.dto.UtilisateurForm;
import com.snsecurity.exception.RegleMetierException;
import com.snsecurity.exception.ResourceNotFoundException;
import com.snsecurity.model.Categorie;
import com.snsecurity.model.Commune;
import com.snsecurity.model.Role;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.repository.CategorieRepository;
import com.snsecurity.repository.UtilisateurAdminRepository;

import lombok.RequiredArgsConstructor;

// Comptes du back-office d'UNE commune : chaque methode recoit la commune de
// l'administrateur connecte et ne lit ni ne modifie rien en dehors.
@Service
@RequiredArgsConstructor
public class UtilisateurService {

    private final UtilisateurAdminRepository utilisateurAdminRepository;
    private final CategorieRepository categorieRepository;
    private final PasswordEncoder passwordEncoder;

    public List<UtilisateurAdmin> lister(Long communeId) {
        return utilisateurAdminRepository.findByCommuneIdOrderByUsernameAsc(communeId);
    }

    // Comptes proposes dans la liste "Assigner a" du detail d'un signalement
    public List<UtilisateurAdmin> listerActifs(Long communeId) {
        return utilisateurAdminRepository.findByCommuneIdAndActifTrueOrderByNomCompletAsc(communeId);
    }

    // Un compte d'une autre commune est traite comme inexistant (404) : on ne
    // confirme meme pas son existence.
    public UtilisateurAdmin trouver(Long id, Long communeId) {
        return utilisateurAdminRepository.findWithCategoriesById(id)
                .filter(u -> u.getCommune() != null && u.getCommune().getId().equals(communeId))
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable"));
    }

    @Transactional
    public UtilisateurAdmin creer(UtilisateurForm form, Commune commune) {
        verifierRoleAutorise(form.getRole());
        String username = form.getUsername().trim();
        if (utilisateurAdminRepository.existsByUsername(username)) {
            throw new RegleMetierException("Cet identifiant est deja utilise.");
        }
        UtilisateurAdmin utilisateur = new UtilisateurAdmin();
        utilisateur.setUsername(username);
        utilisateur.setPassword(passwordEncoder.encode(form.getMotDePasse()));
        utilisateur.setCommune(commune);
        appliquer(form, utilisateur, commune.getId());
        return utilisateurAdminRepository.save(utilisateur);
    }

    // L'identifiant n'est pas modifiable (il sert de cle de connexion) ;
    // un mot de passe vide signifie "ne pas changer". La commune non plus.
    @Transactional
    public UtilisateurAdmin modifier(Long id, UtilisateurForm form, String usernameCourant, Long communeId) {
        verifierRoleAutorise(form.getRole());
        UtilisateurAdmin utilisateur = trouver(id, communeId);
        if (utilisateur.getUsername().equals(usernameCourant) && form.getRole() != Role.ADMIN) {
            throw new RegleMetierException("Vous ne pouvez pas retirer votre propre role administrateur.");
        }
        if (StringUtils.hasText(form.getMotDePasse())) {
            utilisateur.setPassword(passwordEncoder.encode(form.getMotDePasse()));
        }
        appliquer(form, utilisateur, communeId);
        return utilisateurAdminRepository.save(utilisateur);
    }

    // Desactivation plutot que suppression : les signalements gardent la
    // trace de l'agent qui les a traites.
    @Transactional
    public UtilisateurAdmin basculerActif(Long id, String usernameCourant, Long communeId) {
        UtilisateurAdmin utilisateur = trouver(id, communeId);
        if (utilisateur.getUsername().equals(usernameCourant)) {
            throw new RegleMetierException("Vous ne pouvez pas desactiver votre propre compte.");
        }
        utilisateur.setActif(!utilisateur.isActif());
        return utilisateurAdminRepository.save(utilisateur);
    }

    public UtilisateurForm versFormulaire(UtilisateurAdmin utilisateur) {
        UtilisateurForm form = new UtilisateurForm();
        form.setUsername(utilisateur.getUsername());
        form.setNomComplet(utilisateur.getNomComplet());
        form.setEmail(utilisateur.getEmail());
        form.setRole(utilisateur.getRole());
        form.setCategorieIds(utilisateur.getCategories().stream().map(Categorie::getId).collect(Collectors.toSet()));
        return form;
    }

    // Un administrateur de commune ne peut creer que des admins et des agents :
    // le super-administrateur n'est jamais attribuable depuis un formulaire.
    private void verifierRoleAutorise(Role role) {
        if (role == null || !Role.ROLES_COMMUNE.contains(role)) {
            throw new RegleMetierException("Role non autorise.");
        }
    }

    private void appliquer(UtilisateurForm form, UtilisateurAdmin utilisateur, Long communeId) {
        String email = StringUtils.hasText(form.getEmail()) ? form.getEmail().trim().toLowerCase() : null;
        if (email != null && !email.equals(utilisateur.getEmail()) && utilisateurAdminRepository.existsByEmail(email)) {
            throw new RegleMetierException("Cette adresse email est deja utilisee.");
        }
        utilisateur.setNomComplet(form.getNomComplet().trim());
        utilisateur.setEmail(email);
        utilisateur.setRole(form.getRole());
        // Un admin voit tout : on ne lui conserve pas de categories inutiles.
        // Seules les categories de la commune sont retenues (un identifiant
        // d'une autre commune glisse dans le formulaire est ignore).
        utilisateur.setCategories(form.getRole() == Role.AGENT && form.getCategorieIds() != null
                ? categorieRepository.findAllById(form.getCategorieIds()).stream()
                        .filter(c -> c.getCommune() != null && c.getCommune().getId().equals(communeId))
                        .collect(Collectors.toCollection(HashSet::new))
                : new HashSet<>());
    }
}
