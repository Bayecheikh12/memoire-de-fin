package com.snsecurity.service;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.snsecurity.dto.InscriptionCitoyenForm;
import com.snsecurity.dto.MotDePasseForm;
import com.snsecurity.dto.ProfilCitoyenForm;
import com.snsecurity.exception.RegleMetierException;
import com.snsecurity.exception.ResourceNotFoundException;
import com.snsecurity.model.Citoyen;
import com.snsecurity.model.Commune;
import com.snsecurity.repository.CitoyenRepository;
import com.snsecurity.repository.CommuneRepository;
import com.snsecurity.repository.SignalementRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CitoyenService {

    private final CitoyenRepository citoyenRepository;
    private final CommuneRepository communeRepository;
    private final SignalementRepository signalementRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public Citoyen inscrire(InscriptionCitoyenForm form) {
        // Defense en profondeur : @AssertTrue le verifie deja dans le controller.
        if (!form.isConsentement()) {
            throw new RegleMetierException("Vous devez accepter le traitement de vos données pour créer un compte.");
        }
        if (!form.getMotDePasse().equals(form.getConfirmation())) {
            throw new RegleMetierException("Les deux mots de passe ne sont pas identiques.");
        }
        String telephone = normaliserTelephone(form.getTelephone());
        String email = normaliserEmail(form.getEmail());
        verifierDisponibilite(telephone, email, null);
        return citoyenRepository.save(Citoyen.builder()
                .prenom(form.getPrenom().trim())
                .nom(form.getNom().trim())
                .telephone(telephone)
                .email(email)
                .motDePasse(passwordEncoder.encode(form.getMotDePasse()))
                .commune(communeActive(form.getCommuneId()))
                .dateConsentement(LocalDateTime.now())
                .build());
    }

    // Identifiant saisi a la connexion : un e-mail (contient "@") ou un
    // numero de telephone, sous n'importe quelle forme d'ecriture.
    public Optional<Citoyen> trouverParIdentifiant(String identifiant) {
        if (!StringUtils.hasText(identifiant)) {
            return Optional.empty();
        }
        if (identifiant.contains("@")) {
            return citoyenRepository.findByEmail(normaliserEmail(identifiant));
        }
        return citoyenRepository.findByTelephone(normaliserTelephone(identifiant));
    }

    // Le nom d'utilisateur Spring Security d'un citoyen est son telephone.
    public Citoyen trouverParTelephone(String telephone) {
        return citoyenRepository.findByTelephone(telephone)
                .orElseThrow(() -> new ResourceNotFoundException("Compte citoyen introuvable"));
    }

    public ProfilCitoyenForm versFormulaire(Citoyen citoyen) {
        ProfilCitoyenForm form = new ProfilCitoyenForm();
        form.setPrenom(citoyen.getPrenom());
        form.setNom(citoyen.getNom());
        form.setTelephone(citoyen.getTelephone());
        form.setEmail(citoyen.getEmail());
        form.setCommuneId(citoyen.getCommune().getId());
        return form;
    }

    // Renvoie le citoyen mis a jour : si le telephone change, le controller
    // met a jour la session (le telephone sert de nom d'utilisateur).
    @Transactional
    public Citoyen modifierProfil(Long citoyenId, ProfilCitoyenForm form) {
        Citoyen citoyen = trouver(citoyenId);
        String telephone = normaliserTelephone(form.getTelephone());
        String email = normaliserEmail(form.getEmail());
        verifierDisponibilite(telephone, email, citoyenId);
        citoyen.setPrenom(form.getPrenom().trim());
        citoyen.setNom(form.getNom().trim());
        citoyen.setTelephone(telephone);
        citoyen.setEmail(email);
        citoyen.setCommune(communeActive(form.getCommuneId()));
        return citoyenRepository.save(citoyen);
    }

    @Transactional
    public void changerMotDePasse(Long citoyenId, MotDePasseForm form) {
        Citoyen citoyen = trouver(citoyenId);
        if (!passwordEncoder.matches(form.getActuel(), citoyen.getMotDePasse())) {
            throw new RegleMetierException("Le mot de passe actuel est incorrect.");
        }
        if (!form.getNouveau().equals(form.getConfirmation())) {
            throw new RegleMetierException("Les deux nouveaux mots de passe ne sont pas identiques.");
        }
        citoyen.setMotDePasse(passwordEncoder.encode(form.getNouveau()));
        citoyenRepository.save(citoyen);
    }

    // Droit a l'effacement : le compte et ses donnees personnelles sont
    // supprimes. Les signalements restent (la mairie doit pouvoir les traiter
    // et les compter) mais deviennent anonymes et ne sont plus lies a personne.
    // Le mot de passe est redemande pour confirmer une action irreversible.
    @Transactional
    public int supprimerCompte(Long citoyenId, String motDePasse) {
        Citoyen citoyen = trouver(citoyenId);
        if (motDePasse == null || !passwordEncoder.matches(motDePasse, citoyen.getMotDePasse())) {
            throw new RegleMetierException("Mot de passe incorrect : le compte n'a pas été supprimé.");
        }
        int anonymises = signalementRepository.anonymiserSignalementsDuCitoyen(citoyenId);
        citoyenRepository.delete(citoyen);
        return anonymises;
    }

    public static String normaliserTelephone(String saisie) {
        if (saisie == null) {
            return "";
        }
        String nettoye = saisie.trim();
        boolean international = nettoye.startsWith("+");
        String chiffres = nettoye.replaceAll("[^0-9]", "");
        return international ? "+" + chiffres : chiffres;
    }

    private Citoyen trouver(Long id) {
        return citoyenRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compte citoyen introuvable"));
    }

    private Commune communeActive(Long communeId) {
        return communeRepository.findById(communeId)
                .filter(Commune::isActif)
                .orElseThrow(() -> new RegleMetierException("Choisissez une commune de la liste."));
    }

    private void verifierDisponibilite(String telephone, String email, Long idCourant) {
        citoyenRepository.findByTelephone(telephone)
                .filter(c -> !c.getId().equals(idCourant))
                .ifPresent(c -> {
                    throw new RegleMetierException("Un compte existe déjà avec ce numéro de téléphone.");
                });
        if (email != null) {
            citoyenRepository.findByEmail(email)
                    .filter(c -> !c.getId().equals(idCourant))
                    .ifPresent(c -> {
                        throw new RegleMetierException("Un compte existe déjà avec cette adresse e-mail.");
                    });
        }
    }

    private static String normaliserEmail(String email) {
        return StringUtils.hasText(email) ? email.trim().toLowerCase(Locale.ROOT) : null;
    }
}
