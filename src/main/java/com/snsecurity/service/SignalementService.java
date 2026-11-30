package com.snsecurity.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.snsecurity.dto.DeclarantVue;
import com.snsecurity.dto.FiltreSignalement;
import com.snsecurity.dto.SignalementDTO;
import com.snsecurity.exception.AccesRefuseException;
import com.snsecurity.exception.RegleMetierException;
import com.snsecurity.exception.ResourceNotFoundException;
import com.snsecurity.model.Categorie;
import com.snsecurity.model.Citoyen;
import com.snsecurity.model.Commune;
import com.snsecurity.model.HistoriqueStatut;
import com.snsecurity.model.FichierPreuve;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.StatutSignalement;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.notification.NotificationCitoyen;
import com.snsecurity.repository.CategorieRepository;
import com.snsecurity.repository.HistoriqueStatutRepository;
import com.snsecurity.repository.SignalementRepository;
import com.snsecurity.repository.SignalementRepository.CategorieStat;
import com.snsecurity.repository.SignalementSpecifications;
import com.snsecurity.repository.UtilisateurAdminRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SignalementService {

    public static final Sort TRI_PLUS_RECENTS = Sort.by(Sort.Direction.DESC, "dateCreation");

    private final SignalementRepository signalementRepository;
    private final CategorieRepository categorieRepository;
    private final FileStorageService fileStorageService;
    private final UtilisateurAdminRepository utilisateurAdminRepository;
    private final ApplicationEventPublisher evenements;
    private final HistoriqueStatutRepository historiqueStatutRepository;

    private static final Pattern FORMAT_REFERENCE = Pattern.compile("^(\\d{1,9})/(\\d{4})$");

    static final String MESSAGE_PRISE_EN_CHARGE =
            "Votre signalement a ete pris en charge par les services de la mairie. Nous vous tiendrons informe.";

    // citoyen : compte connecte qui depose le signalement, obligatoire. Il
    // n'est jamais lu dans le formulaire : le controller le prend dans la
    // session authentifiee. Le signalement reste lie au compte meme s'il est
    // anonyme : c'est ce qui permet au citoyen de le retrouver.
    @Transactional
    public Signalement creer(SignalementDTO dto, Citoyen citoyen) {
        if (citoyen == null) {
            throw new AccesRefuseException("Connectez-vous pour deposer un signalement.");
        }
        Categorie categorie = categorieRepository.findById(dto.getCategorieId())
                .orElseThrow(() -> new ResourceNotFoundException("Categorie introuvable"));

        // La commune destinataire est celle de la categorie : un citoyen ne
        // peut pas envoyer une categorie d'une commune vers une autre.
        Commune commune = categorie.getCommune();
        if (commune == null || !commune.isActif()) {
            throw new RegleMetierException("Cette commune ne recoit pas de signalements pour le moment.");
        }
        if (dto.getCommuneId() != null && !dto.getCommuneId().equals(commune.getId())) {
            throw new RegleMetierException("La categorie choisie n'appartient pas a cette commune.");
        }

        // La precision n'a de sens que pour "Autre" : obligatoire dans ce cas
        // (defense en profondeur, le controller la verifie deja), et ignoree
        // pour toute autre categorie.
        String precision = null;
        if (categorie.isAutre()) {
            if (!StringUtils.hasText(dto.getPrecisionCategorie())) {
                throw new RegleMetierException("Precisez le type de probleme pour la categorie Autre.");
            }
            precision = dto.getPrecisionCategorie().trim();
        }

        Signalement signalement = Signalement.builder()
                .titre(dto.getTitre())
                .description(dto.getDescription())
                .localisation(dto.getLocalisation())
                .categorie(categorie)
                .commune(commune)
                .citoyen(citoyen)
                .precisionCategorie(precision)
                .statut(StatutSignalement.NOUVEAU)
                .anonyme(dto.isAnonyme())
                .build();

        // Latitude et longitude vont toujours par paire : une seule des deux
        // (formulaire trafique) ne permettrait pas de placer le point.
        if (dto.getLatitude() != null && dto.getLongitude() != null) {
            signalement.setLatitude(dto.getLatitude());
            signalement.setLongitude(dto.getLongitude());
        }

        // Coordonnees du declarant : copiees depuis le compte (jamais depuis le
        // formulaire, qu'un citoyen pourrait remplir au nom d'un autre). Un
        // signalement anonyme n'en enregistre aucune : la mairie ne voit que
        // "Citoyen anonyme" (voir declarant()).
        if (!dto.isAnonyme()) {
            signalement.setNomDeclarant(citoyen.getNomComplet());
            signalement.setEmailDeclarant(citoyen.getEmail());
            signalement.setTelephoneDeclarant(citoyen.getTelephone());
        }

        List<FichierPreuve> fichiers = fileStorageService.stocker(dto.getFichiers());
        fichiers.forEach(signalement::ajouterFichier);

        Signalement enregistre = enregistrerAvecReference(signalement);
        notifier(enregistre, NotificationCitoyen.Type.RECU);
        return enregistre;
    }

    // La reference (001/2026...) est calculee dans la meme transaction que
    // l'enregistrement : nombre de signalements deja crees dans l'annee + 1.
    // Si deux envois simultanes obtenaient le meme numero, la contrainte
    // unique sur "reference" ferait echouer le second au lieu de dupliquer.
    // Public pour que le jeu de donnees de demonstration suive la meme regle.
    @Transactional
    public Signalement enregistrerAvecReference(Signalement signalement) {
        if (signalement.getDateCreation() == null) {
            signalement.setDateCreation(LocalDateTime.now());
        }
        signalement.setReference(genererReference(signalement.getDateCreation().getYear()));
        return signalementRepository.save(signalement);
    }

    public Signalement trouverParId(Long id) {
        return signalementRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Signalement introuvable (id=" + id + ")"));
    }

    // Variante back-office : refuse l'acces a un signalement hors perimetre.
    public Signalement trouverParId(Long id, Perimetre perimetre) {
        Signalement signalement = trouverParId(id);
        if (!perimetre.couvre(signalement)) {
            throw new AccesRefuseException("Ce signalement ne fait pas partie de votre perimetre.");
        }
        return signalement;
    }

    public Optional<Signalement> trouverParReference(String reference) {
        return signalementRepository.findByReference(reference);
    }

    public Page<Signalement> rechercher(FiltreSignalement filtre, Perimetre perimetre, int page, int taille) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), taille, TRI_PLUS_RECENTS);
        return signalementRepository.findAll(SignalementSpecifications.selon(filtre, perimetre), pageable);
    }

    // Sans pagination : export CSV et carte.
    public List<Signalement> lister(FiltreSignalement filtre, Perimetre perimetre) {
        return signalementRepository.findAll(SignalementSpecifications.selon(filtre, perimetre), TRI_PLUS_RECENTS);
    }

    @Transactional
    public Signalement changerStatut(Long id, StatutSignalement nouveauStatut, String reponseAdmin, Perimetre perimetre) {
        return changerStatut(id, nouveauStatut, reponseAdmin, perimetre, null);
    }

    // username : compte qui fait le changement, inscrit dans l'historique.
    @Transactional
    public Signalement changerStatut(Long id, StatutSignalement nouveauStatut, String reponseAdmin, Perimetre perimetre,
                                     String username) {
        Signalement signalement = trouverParId(id, perimetre);
        StatutSignalement ancienStatut = signalement.getStatut();
        // Retour au plaignant (manuel PACASEN) : chaque changement de statut
        // s'accompagne d'un message au citoyen, affiche sur /suivi et envoye
        // par e-mail. Pour une cloture, ce message en donne le motif.
        if (!StringUtils.hasText(reponseAdmin)) {
            boolean cloture = nouveauStatut == StatutSignalement.RESOLU || nouveauStatut == StatutSignalement.REJETE;
            throw new RegleMetierException(cloture
                    ? "Indiquez le motif de la cloture dans la reponse au citoyen."
                    : "Ecrivez un message au citoyen pour l'informer du changement de statut.");
        }
        reponseAdmin = reponseAdmin.trim();
        if (nouveauStatut == StatutSignalement.RESOLU && signalement.getStatut() != StatutSignalement.RESOLU) {
            signalement.setDateResolution(LocalDateTime.now());
        } else if (nouveauStatut != StatutSignalement.RESOLU) {
            signalement.setDateResolution(null);
        }
        boolean change = signalement.getStatut() != nouveauStatut
                || !java.util.Objects.equals(signalement.getReponseAdmin(), reponseAdmin);
        signalement.setStatut(nouveauStatut);
        signalement.setReponseAdmin(reponseAdmin);
        Signalement enregistre = signalementRepository.save(signalement);
        journaliser(enregistre, ancienStatut, nouveauStatut, username);
        if (change) {
            notifier(enregistre, NotificationCitoyen.Type.STATUT_CHANGE);
        }
        return enregistre;
    }

    // Reserve a l'admin (verifie par SecurityConfig). agentId null = desassigner.
    // L'agent choisi doit appartenir a la commune du signalement.
    @Transactional
    public Signalement assigner(Long id, Long agentId, Perimetre perimetre) {
        Signalement signalement = trouverParId(id, perimetre);
        if (agentId == null) {
            signalement.setAgentAssigne(null);
        } else {
            UtilisateurAdmin agent = utilisateurAdminRepository.findById(agentId)
                    .filter(a -> a.getCommune() != null && signalement.getCommune() != null
                            && a.getCommune().getId().equals(signalement.getCommune().getId()))
                    .orElseThrow(() -> new ResourceNotFoundException("Agent introuvable"));
            if (!agent.isActif()) {
                throw new RegleMetierException("Impossible d'assigner un compte desactive.");
            }
            signalement.setAgentAssigne(agent);
        }
        return signalementRepository.save(signalement);
    }

    // L'utilisateur connecte s'assigne lui-meme un signalement de son perimetre ;
    // un signalement encore NOUVEAU passe alors EN_COURS.
    @Transactional
    public Signalement prendreEnCharge(Long id, String username, Perimetre perimetre) {
        Signalement signalement = trouverParId(id, perimetre);
        UtilisateurAdmin utilisateur = utilisateurAdminRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Compte introuvable"));
        signalement.setAgentAssigne(utilisateur);
        boolean change = signalement.getStatut() == StatutSignalement.NOUVEAU;
        if (change) {
            journaliser(signalement, StatutSignalement.NOUVEAU, StatutSignalement.EN_COURS, username);
            signalement.setStatut(StatutSignalement.EN_COURS);
            // Le passage a "En cours" est un changement de statut : le citoyen
            // recoit un message, meme si personne ne l'a encore redige.
            if (!StringUtils.hasText(signalement.getReponseAdmin())) {
                signalement.setReponseAdmin(MESSAGE_PRISE_EN_CHARGE);
            }
        }
        Signalement enregistre = signalementRepository.save(signalement);
        if (change) {
            notifier(enregistre, NotificationCitoyen.Type.STATUT_CHANGE);
        }
        return enregistre;
    }

    // Seule source des informations sur le declarant pour le back-office
    // (detail, et toute future liste, export ou API) : pour un signalement
    // anonyme, ni le nom, ni le telephone, ni l'e-mail ne sortent d'ici, et le
    // compte citoyen lie n'est jamais lu.
    public static DeclarantVue declarant(Signalement signalement) {
        if (signalement.isAnonyme()) {
            return DeclarantVue.anonyme();
        }
        return new DeclarantVue(false, signalement.getNomDeclarant(), signalement.getTelephoneDeclarant(),
                signalement.getEmailDeclarant());
    }

    // Page de confirmation : uniquement pour l'auteur du signalement.
    public Signalement signalementDuCitoyenParReference(String reference, Long citoyenId) {
        return signalementRepository.findByReference(reference)
                .filter(s -> s.getCitoyen() != null && s.getCitoyen().getId().equals(citoyenId))
                .orElseThrow(() -> new ResourceNotFoundException("Signalement introuvable"));
    }

    // Historique des statuts, du plus ancien au plus recent.
    public List<HistoriqueStatut> historique(Long signalementId) {
        return historiqueStatutRepository.findBySignalementIdOrderByDateAscIdAsc(signalementId);
    }

    // "Mes signalements" : uniquement ceux deposes depuis ce compte.
    public List<Signalement> signalementsDuCitoyen(Long citoyenId) {
        return signalementRepository.findByCitoyenIdOrderByDateCreationDesc(citoyenId);
    }

    // Un signalement d'un autre citoyen est traite comme inexistant (404).
    public Signalement signalementDuCitoyen(Long id, Long citoyenId) {
        return signalementRepository.findByIdAndCitoyenId(id, citoyenId)
                .orElseThrow(() -> new ResourceNotFoundException("Signalement introuvable"));
    }

    public List<CategorieStat> compterParCategorie() {
        return signalementRepository.compterParCategorie();
    }

    // Numero d'ordre sur 3 chiffres (au moins) + annee : 001/2026, 042/2026,
    // 1000/2026. Le compteur repart a 001 chaque annee.
    private String genererReference(int annee) {
        long dejaCrees = signalementRepository.countByDateCreationGreaterThanEqualAndDateCreationLessThan(
                LocalDate.of(annee, 1, 1).atStartOfDay(), LocalDate.of(annee + 1, 1, 1).atStartOfDay());
        return formaterReference(dejaCrees + 1, annee);
    }

    public static String formaterReference(long numero, int annee) {
        return String.format("%03d/%d", numero, annee);
    }

    // Saisie du citoyen sur /suivi : "42/2026", " 042 / 2026 " ou "001/2026"
    // designent tous la meme reference. Une saisie qui n'a pas ce format est
    // renvoyee telle quelle (nettoyee), la recherche ne trouvera simplement rien.
    public static String normaliserReference(String saisie) {
        if (saisie == null) {
            return "";
        }
        String nettoyee = saisie.replaceAll("\\s+", "");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d{1,9})/(\\d{4})$").matcher(nettoyee);
        if (!m.matches()) {
            return nettoyee.toUpperCase();
        }
        return formaterReference(Long.parseLong(m.group(1)), Integer.parseInt(m.group(2)));
    }

    // Une ligne d'historique par changement effectif de statut (un simple
    // nouveau message sans changement de statut n'en cree pas).
    private void journaliser(Signalement signalement, StatutSignalement ancien, StatutSignalement nouveau, String username) {
        if (ancien == nouveau) {
            return;
        }
        String auteur = username == null ? null : utilisateurAdminRepository.findByUsername(username)
                .map(UtilisateurAdmin::getNomAffiche)
                .orElse(username);
        historiqueStatutRepository.save(HistoriqueStatut.builder()
                .signalement(signalement)
                .ancienStatut(ancien)
                .nouveauStatut(nouveau)
                .auteur(auteur)
                .build());
    }

    // Prepare le message pendant la transaction ; NotificationService l'envoie
    // apres le commit. Rien n'est envoye pour un signalement anonyme ou sans
    // adresse e-mail.
    private void notifier(Signalement s, NotificationCitoyen.Type type) {
        if (s.isAnonyme() || s.getEmailDeclarant() == null || s.getEmailDeclarant().isBlank()) {
            return;
        }
        evenements.publishEvent(new NotificationCitoyen(type, s.getEmailDeclarant(), s.getNomDeclarant(),
                s.getReference(), s.getTitre(),
                s.getStatut().getLibelle(), s.getReponseAdmin()));
    }
}
