package com.snsecurity.service;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.snsecurity.dto.CommuneForm;
import com.snsecurity.dto.StatistiqueCommune;
import com.snsecurity.dto.UtilisateurForm;
import com.snsecurity.exception.RegleMetierException;
import com.snsecurity.exception.ResourceNotFoundException;
import com.snsecurity.model.Categorie;
import com.snsecurity.model.Commune;
import com.snsecurity.model.Role;
import com.snsecurity.model.StatutSignalement;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.repository.CategorieRepository;
import com.snsecurity.repository.CommuneRepository;
import com.snsecurity.repository.SignalementRepository;
import com.snsecurity.repository.UtilisateurAdminRepository;

import lombok.RequiredArgsConstructor;

// Communes et administrateurs de commune : reserve au super-administrateur
// (controle par SecurityConfig sur /super-admin/**).
@Service
@RequiredArgsConstructor
public class CommuneService {

    private final CommuneRepository communeRepository;
    private final CategorieRepository categorieRepository;
    private final SignalementRepository signalementRepository;
    private final UtilisateurAdminRepository utilisateurAdminRepository;
    private final UtilisateurService utilisateurService;

    @Value("${app.commune.nom:Thiaroye-sur-Mer}")
    private String nomCommunePilote;

    @Value("${app.commune.code:THIAROYE-SUR-MER}")
    private String codeCommunePilote;

    public List<Commune> lister() {
        return communeRepository.findAllByOrderByNomAsc();
    }

    public List<Commune> listerActives() {
        return communeRepository.findByActifTrueOrderByNomAsc();
    }

    public Commune trouver(Long id) {
        return communeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Commune introuvable"));
    }

    // Commune pilote (Thiaroye-sur-Mer), creee au premier demarrage.
    @Transactional
    public Commune communePiloteOuCreer() {
        String code = normaliserCode(codeCommunePilote);
        return communeRepository.findByCode(code)
                .or(() -> communeRepository.findByNomIgnoreCase(nomCommunePilote))
                .orElseGet(() -> communeRepository.save(Commune.builder()
                        .nom(nomCommunePilote)
                        .code(code)
                        .build()));
    }

    @Transactional
    public Commune creer(CommuneForm form) {
        String nom = form.getNom().trim();
        String code = normaliserCode(form.getCode());
        verifierDisponible(nom, code, null);
        Commune commune = communeRepository.save(Commune.builder().nom(nom).code(code).build());
        initialiserCategories(commune);
        return commune;
    }

    @Transactional
    public Commune modifier(Long id, CommuneForm form) {
        Commune commune = trouver(id);
        String nom = form.getNom().trim();
        String code = normaliserCode(form.getCode());
        verifierDisponible(nom, code, id);
        commune.setNom(nom);
        commune.setCode(code);
        return communeRepository.save(commune);
    }

    // Desactivation plutot que suppression : les signalements et l'historique
    // de la commune sont conserves, elle ne recoit simplement plus rien.
    @Transactional
    public Commune basculerActif(Long id) {
        Commune commune = trouver(id);
        commune.setActif(!commune.isActif());
        return communeRepository.save(commune);
    }

    // Premier administrateur (ou administrateur supplementaire) d'une commune.
    @Transactional
    public UtilisateurAdmin creerAdministrateur(Long communeId, UtilisateurForm form) {
        Commune commune = trouver(communeId);
        form.setRole(Role.ADMIN);
        form.getCategorieIds().clear();
        return utilisateurService.creer(form, commune);
    }

    public List<UtilisateurAdmin> administrateurs(Long communeId) {
        return utilisateurAdminRepository.findByCommuneIdAndRoleInOrderByUsernameAsc(communeId, List.of(Role.ADMIN));
    }

    // Categories proposees a une nouvelle commune ; "Autre" est toujours
    // presente (verifiee a chaque demarrage pour toutes les communes).
    @Transactional
    public void initialiserCategories(Commune commune) {
        if (!categorieRepository.existsByCommuneId(commune.getId())) {
            categorieRepository.saveAll(List.of(
                    categorie(commune, "Insalubrite", "Dechets, ordures, eaux stagnantes", "bi-trash"),
                    categorie(commune, "Infrastructures", "Routes, trottoirs, batiments publics endommages", "bi-cone-striped"),
                    categorie(commune, "Securite", "Eclairage defaillant, zones a risque", "bi-shield-exclamation"),
                    categorie(commune, "Transport", "Transport en commun, circulation", "bi-bus-front")));
        }
        if (categorieRepository.findByCommuneIdAndNom(commune.getId(), Categorie.NOM_AUTRE).isEmpty()) {
            categorieRepository.save(categorie(commune, Categorie.NOM_AUTRE,
                    "Problème qui n'entre dans aucune autre catégorie", "bi-three-dots"));
        }
    }

    // Tableau "toutes communes" : deux requetes d'agregation (GROUP BY), puis
    // assemblage en memoire, sans charger aucun signalement.
    @Transactional(readOnly = true)
    public List<StatistiqueCommune> statistiquesParCommune() {
        Map<Long, Map<StatutSignalement, Long>> parStatut = new HashMap<>();
        for (SignalementRepository.StatutParCommune ligne : signalementRepository.compterParCommuneEtStatut()) {
            parStatut.computeIfAbsent(ligne.getCommuneId(), k -> new EnumMap<>(StatutSignalement.class))
                    .put(ligne.getStatut(), ligne.getTotal());
        }
        Map<Long, Map<Role, Long>> parRole = new HashMap<>();
        for (UtilisateurAdminRepository.CompteParCommune ligne : utilisateurAdminRepository.compterParCommune()) {
            parRole.computeIfAbsent(ligne.getCommuneId(), k -> new EnumMap<>(Role.class))
                    .put(ligne.getRole(), ligne.getTotal());
        }
        return lister().stream().map(c -> {
            Map<StatutSignalement, Long> s = parStatut.getOrDefault(c.getId(), Map.of());
            Map<Role, Long> r = parRole.getOrDefault(c.getId(), Map.of());
            long total = s.values().stream().mapToLong(Long::longValue).sum();
            return new StatistiqueCommune(c, total,
                    s.getOrDefault(StatutSignalement.NOUVEAU, 0L),
                    s.getOrDefault(StatutSignalement.EN_COURS, 0L),
                    s.getOrDefault(StatutSignalement.RESOLU, 0L),
                    s.getOrDefault(StatutSignalement.REJETE, 0L),
                    r.getOrDefault(Role.ADMIN, 0L),
                    r.getOrDefault(Role.AGENT, 0L));
        }).toList();
    }

    public CommuneForm versFormulaire(Commune commune) {
        CommuneForm form = new CommuneForm();
        form.setNom(commune.getNom());
        form.setCode(commune.getCode());
        return form;
    }

    public static String normaliserCode(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }

    private void verifierDisponible(String nom, String code, Long idCourant) {
        communeRepository.findByNomIgnoreCase(nom)
                .filter(c -> !c.getId().equals(idCourant))
                .ifPresent(c -> {
                    throw new RegleMetierException("Une commune porte deja ce nom.");
                });
        communeRepository.findByCode(code)
                .filter(c -> !c.getId().equals(idCourant))
                .ifPresent(c -> {
                    throw new RegleMetierException("Ce code est deja utilise par une autre commune.");
                });
    }

    private Categorie categorie(Commune commune, String nom, String description, String icone) {
        return Categorie.builder().commune(commune).nom(nom).description(description).icone(icone).build();
    }
}
