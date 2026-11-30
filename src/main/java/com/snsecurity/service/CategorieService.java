package com.snsecurity.service;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.snsecurity.dto.CategorieForm;
import com.snsecurity.exception.RegleMetierException;
import com.snsecurity.exception.ResourceNotFoundException;
import com.snsecurity.model.Categorie;
import com.snsecurity.model.Commune;
import com.snsecurity.repository.CategorieRepository;
import com.snsecurity.repository.SignalementRepository;
import com.snsecurity.repository.UtilisateurAdminRepository;

import lombok.RequiredArgsConstructor;

// Categories d'UNE commune : l'administrateur ne voit et ne modifie que
// celles de sa commune.
@Service
@RequiredArgsConstructor
public class CategorieService {

    // "Autre" toujours en dernier (formulaire citoyen, accueil, filtres).
    private static final Comparator<Categorie> AUTRE_EN_DERNIER = Comparator.comparing(Categorie::isAutre);

    private final CategorieRepository categorieRepository;
    private final SignalementRepository signalementRepository;
    private final UtilisateurAdminRepository utilisateurAdminRepository;

    public List<Categorie> lister(Long communeId) {
        return categorieRepository.findByCommuneIdOrderByNomAsc(communeId).stream()
                .sorted(AUTRE_EN_DERNIER)
                .toList();
    }

    // Formulaire citoyen : categories de toutes les communes actives.
    public List<Categorie> listerCommunesActives() {
        return categorieRepository.findByCommuneActifTrueOrderByNomAsc().stream()
                .sorted(AUTRE_EN_DERNIER)
                .toList();
    }

    public Categorie trouver(Long id, Long communeId) {
        return categorieRepository.findByIdAndCommuneId(id, communeId)
                .orElseThrow(() -> new ResourceNotFoundException("Categorie introuvable"));
    }

    @Transactional
    public Categorie creer(CategorieForm form, Commune commune) {
        verifierNomDisponible(form.getNom().trim(), null, commune.getId());
        Categorie categorie = new Categorie();
        categorie.setCommune(commune);
        appliquer(form, categorie);
        return categorieRepository.save(categorie);
    }

    @Transactional
    public Categorie modifier(Long id, CategorieForm form, Long communeId) {
        Categorie categorie = trouver(id, communeId);
        verifierNomDisponible(form.getNom().trim(), id, communeId);
        // "Autre" est reperee par son nom (Categorie.NOM_AUTRE) : la renommer
        // casserait le champ de precision et la visibilite pour les agents.
        if (categorie.isAutre() && !Categorie.NOM_AUTRE.equalsIgnoreCase(form.getNom().trim())) {
            throw new RegleMetierException("La categorie \"Autre\" ne peut pas etre renommee.");
        }
        appliquer(form, categorie);
        return categorieRepository.save(categorie);
    }

    // Suppression refusee si la categorie sert encore : les signalements
    // existants perdraient leur classement, et les agents leur perimetre.
    @Transactional
    public void supprimer(Long id, Long communeId) {
        Categorie categorie = trouver(id, communeId);
        if (categorie.isAutre()) {
            throw new RegleMetierException("La categorie \"Autre\" est necessaire et ne peut pas etre supprimee.");
        }
        if (signalementRepository.existsByCategorieId(id)) {
            throw new RegleMetierException("La categorie \"" + categorie.getNom()
                    + "\" contient des signalements : elle ne peut pas etre supprimee.");
        }
        if (utilisateurAdminRepository.existsByCategoriesId(id)) {
            throw new RegleMetierException("La categorie \"" + categorie.getNom()
                    + "\" est attribuee a des agents : retirez-la d'abord de leur perimetre.");
        }
        categorieRepository.delete(categorie);
    }

    public CategorieForm versFormulaire(Categorie categorie) {
        CategorieForm form = new CategorieForm();
        form.setNom(categorie.getNom());
        form.setDescription(categorie.getDescription());
        form.setIcone(categorie.getIcone());
        return form;
    }

    private void verifierNomDisponible(String nom, Long idCourant, Long communeId) {
        categorieRepository.findByCommuneIdAndNom(communeId, nom)
                .filter(existante -> !existante.getId().equals(idCourant))
                .ifPresent(existante -> {
                    throw new RegleMetierException("Une categorie porte deja ce nom.");
                });
    }

    private void appliquer(CategorieForm form, Categorie categorie) {
        categorie.setNom(form.getNom().trim());
        categorie.setDescription(form.getDescription());
        categorie.setIcone(form.getIcone());
    }
}
