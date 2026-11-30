package com.snsecurity.config;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.snsecurity.model.Categorie;
import com.snsecurity.model.Citoyen;
import com.snsecurity.model.Commune;
import com.snsecurity.model.HistoriqueStatut;
import com.snsecurity.model.Role;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.StatutSignalement;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.repository.CategorieRepository;
import com.snsecurity.repository.CitoyenRepository;
import com.snsecurity.repository.HistoriqueStatutRepository;
import com.snsecurity.repository.UtilisateurAdminRepository;
import com.snsecurity.service.CommuneService;
import com.snsecurity.service.SignalementService;

import lombok.RequiredArgsConstructor;

// Jeu de donnees minimal pour pouvoir utiliser l'application des le premier
// demarrage. Execute APRES CommuneMigration (qui cree la commune pilote).
// Idempotent (ne fait rien si les donnees existent deja) :
// - categories par defaut + "Autre" pour chaque commune ;
// - un compte super-administrateur s'il n'en existe aucun ;
// - un compte admin pour la commune pilote s'il n'en existe aucun.
// Si app.demo.enabled=true, ajoute aussi un compte agent, un compte citoyen et
// des signalements fictifs repartis sur Thiaroye-sur-Mer, pour que graphiques
// et carte ne soient pas vides.
@Component
@Order(2)
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private static final String USERNAME_AGENT_DEMO = "agent";
    private static final String TELEPHONE_CITOYEN_DEMO = "771234567";
    private static final String NOM_CITOYEN_DEMO = "Awa Diop";
    private static final int NOMBRE_SIGNALEMENTS_DEMO = 40;

    // Secteurs fictifs de Thiaroye-sur-Mer (donnees de demonstration) :
    // nom affiche + coordonnees approximatives autour de la commune.
    private static final List<Object[]> QUARTIERS = List.of(
            new Object[]{"secteur 1", 14.7489, -17.3807},
            new Object[]{"secteur 2", 14.7455, -17.376},
            new Object[]{"secteur 3", 14.752, -17.385},
            new Object[]{"secteur 4", 14.743, -17.388},
            new Object[]{"secteur 5", 14.7505, -17.372},
            new Object[]{"secteur 6", 14.747, -17.392});

    // Titres d'exemple par categorie (reperee par son nom, pas par sa position :
    // l'ajout de "Autre" ne doit pas decaler les titres).
    private static final Map<String, List<String>> TITRES = Map.of(
            "Infrastructures", List.of("Route defoncee apres la pluie", "Trottoir effondre", "Feu tricolore en panne", "Passerelle pietonne endommagee"),
            "Insalubrite", List.of("Depot sauvage d'ordures", "Eaux usees stagnantes", "Caniveau bouche", "Poubelles non ramassees depuis une semaine"),
            "Securite", List.of("Lampadaires eteints", "Cable electrique a nu", "Zone mal eclairee la nuit", "Bouche d'egout sans couvercle"),
            "Transport", List.of("Abribus detruit", "Embouteillage permanent au carrefour", "Signalisation effacee", "Stationnement anarchique"),
            Categorie.NOM_AUTRE, List.of("Arbre tombe sur la voie", "Animaux errants", "Bruit nocturne persistant"));

    // Precisions saisies par le citoyen pour la categorie "Autre"
    private static final List<String> PRECISIONS_AUTRE = List.of("Espaces verts", "Animaux en divagation", "Nuisances sonores");

    // Categories confiees a l'agent de demonstration
    private static final List<String> CATEGORIES_AGENT_DEMO = List.of("Infrastructures", "Insalubrite");

    private static final List<String> DECLARANTS = List.of(NOM_CITOYEN_DEMO, "Moussa Ndiaye", "Fatou Sow", "Ibrahima Fall", "Aminata Ba");

    private final CategorieRepository categorieRepository;
    private final UtilisateurAdminRepository utilisateurAdminRepository;
    private final CitoyenRepository citoyenRepository;
    private final com.snsecurity.repository.CommuneRepository communeRepository;
    private final HistoriqueStatutRepository historiqueStatutRepository;
    private final PasswordEncoder passwordEncoder;
    private final SignalementService signalementService;
    private final CommuneService communeService;

    @Value("${app.admin.username:admin}")
    private String adminUsername;

    @Value("${app.admin.password:passer}")
    private String adminPassword;

    @Value("${app.super-admin.username:superadmin}")
    private String superAdminUsername;

    @Value("${app.super-admin.password:passer}")
    private String superAdminPassword;

    @Value("${app.demo.enabled:false}")
    private boolean demoActivee;

    @Value("${app.demo.agent-password:passer}")
    private String agentPassword;

    @Value("${app.demo.citoyen-password:passer}")
    private String citoyenPassword;

    @Override
    public void run(String... args) {
        Commune pilote = communeService.communePiloteOuCreer();
        // Verifie a chaque demarrage pour toutes les communes : une base creee
        // avant l'arrivee de "Autre" la recoit ainsi automatiquement.
        communeService.lister().forEach(communeService::initialiserCategories);
        creerSuperAdmin();
        creerAdminParDefaut(pilote);
        if (demoActivee) {
            Citoyen citoyen = creerCitoyenDemo(pilote);
            creerDonneesDemo(pilote, citoyen);
            creerCommunesDemo();
        }
    }

    private void creerSuperAdmin() {
        if (utilisateurAdminRepository.existsByRole(Role.SUPER_ADMIN)) {
            return;
        }
        if (utilisateurAdminRepository.existsByUsername(superAdminUsername)) {
            log.error("Impossible de creer le super-administrateur : l'identifiant '{}' est deja pris.", superAdminUsername);
            return;
        }
        utilisateurAdminRepository.save(UtilisateurAdmin.builder()
                .username(superAdminUsername)
                .password(passwordEncoder.encode(superAdminPassword))
                .nomComplet("Super-administrateur")
                .role(Role.SUPER_ADMIN)
                .build());
        log.warn("Compte super-administrateur cree (username='{}'). Changez son mot de passe en production.", superAdminUsername);
    }

    private void creerAdminParDefaut(Commune pilote) {
        if (utilisateurAdminRepository.existsByCommuneIdAndRole(pilote.getId(), Role.ADMIN)
                || utilisateurAdminRepository.existsByUsername(adminUsername)) {
            return;
        }
        utilisateurAdminRepository.save(UtilisateurAdmin.builder()
                .username(adminUsername)
                .password(passwordEncoder.encode(adminPassword))
                .nomComplet("Administrateur")
                .role(Role.ADMIN)
                .commune(pilote)
                .build());
        log.warn("Compte admin par defaut cree (username='{}'). Changez son mot de passe immediatement en production.", adminUsername);
    }

    private Citoyen creerCitoyenDemo(Commune pilote) {
        return citoyenRepository.findByTelephone(TELEPHONE_CITOYEN_DEMO).orElseGet(() -> {
            log.info("Compte citoyen de demonstration cree (telephone '{}')", TELEPHONE_CITOYEN_DEMO);
            return citoyenRepository.save(Citoyen.builder()
                    .prenom("Awa")
                    .nom("Diop")
                    .telephone(TELEPHONE_CITOYEN_DEMO)
                    .email("awa.diop@example.com")
                    .motDePasse(passwordEncoder.encode(citoyenPassword))
                    .commune(pilote)
                    .build());
        });
    }

    // Execute une seule fois : la presence du compte agent de demo sert de marqueur.
    private void creerDonneesDemo(Commune pilote, Citoyen citoyenDemo) {
        if (utilisateurAdminRepository.existsByUsername(USERNAME_AGENT_DEMO)) {
            return;
        }
        List<Categorie> categories = categorieRepository.findByCommuneIdOrderByNomAsc(pilote.getId());
        if (categories.isEmpty()) {
            return;
        }

        UtilisateurAdmin agent = utilisateurAdminRepository.save(UtilisateurAdmin.builder()
                .username(USERNAME_AGENT_DEMO)
                .password(passwordEncoder.encode(agentPassword))
                .nomComplet("Mamadou Diallo")
                .email("agent.demo@example.com")
                .role(Role.AGENT)
                .commune(pilote)
                .categories(new HashSet<>(categories.stream()
                        .filter(c -> CATEGORIES_AGENT_DEMO.contains(c.getNom()))
                        .toList()))
                .build());

        // Graine fixe : les memes donnees a chaque installation, utile pour
        // des captures d'ecran reproductibles dans le memoire.
        Random aleatoire = new Random(2026);
        LocalDateTime maintenant = LocalDateTime.now();

        List<Signalement> signalements = new ArrayList<>();
        for (int i = 0; i < NOMBRE_SIGNALEMENTS_DEMO; i++) {
            int indexCategorie = aleatoire.nextInt(categories.size());
            Categorie categorie = categories.get(indexCategorie);
            List<String> titres = TITRES.getOrDefault(categorie.getNom(), List.of("Probleme constate dans le quartier"));
            Object[] quartier = QUARTIERS.get(aleatoire.nextInt(QUARTIERS.size()));

            // Plus un signalement est ancien, plus il a de chances d'etre traite
            int ageJours = aleatoire.nextInt(330);
            LocalDateTime dateCreation = maintenant.minusDays(ageJours).minusHours(aleatoire.nextInt(24));
            StatutSignalement statut = statutDemo(ageJours, aleatoire);

            boolean anonyme = aleatoire.nextInt(3) == 0;
            Signalement signalement = Signalement.builder()
                    .titre(titres.get(aleatoire.nextInt(titres.size())))
                    .description("Signalement de demonstration : probleme constate par un habitant du "
                            + quartier[0] + ". Merci d'intervenir rapidement.")
                    .localisation(pilote.getNom() + ", " + quartier[0])
                    .latitude((Double) quartier[1] + (aleatoire.nextDouble() - 0.5) * 0.012)
                    .longitude((Double) quartier[2] + (aleatoire.nextDouble() - 0.5) * 0.012)
                    .categorie(categorie)
                    .commune(pilote)
                    .precisionCategorie(categorie.isAutre()
                            ? PRECISIONS_AUTRE.get(aleatoire.nextInt(PRECISIONS_AUTRE.size())) : null)
                    .statut(statut)
                    .anonyme(anonyme)
                    .dateCreation(dateCreation)
                    .build();

            if (!anonyme) {
                String nom = DECLARANTS.get(aleatoire.nextInt(DECLARANTS.size()));
                signalement.setNomDeclarant(nom);
                signalement.setEmailDeclarant(nom.toLowerCase().replace(' ', '.') + "@example.com");
                // Les signalements d'Awa Diop apparaissent dans "Mes signalements"
                // du compte citoyen de demonstration.
                if (NOM_CITOYEN_DEMO.equals(nom)) {
                    signalement.setCitoyen(citoyenDemo);
                }
            }
            if (statut != StatutSignalement.NOUVEAU && agent.getCategories().contains(categorie)) {
                signalement.setAgentAssigne(agent);
            }
            if (statut == StatutSignalement.RESOLU) {
                LocalDateTime resolution = dateCreation.plusDays(1 + aleatoire.nextInt(20));
                signalement.setDateResolution(resolution.isAfter(maintenant) ? maintenant : resolution);
                signalement.setReponseAdmin("Intervention realisee par les services municipaux. Merci pour votre signalement.");
            } else if (statut == StatutSignalement.REJETE) {
                signalement.setReponseAdmin("Ce probleme ne releve pas de la competence de la commune.");
            } else if (statut == StatutSignalement.EN_COURS) {
                signalement.setReponseAdmin("Une equipe a ete mandatee, intervention prevue prochainement.");
            }

            signalements.add(signalement);
        }
        // Enregistres du plus ancien au plus recent : les numeros (001/2026,
        // 002/2026...) suivent ainsi l'ordre chronologique, comme en vrai.
        signalements.sort(Comparator.comparing(Signalement::getDateCreation));
        for (Signalement signalement : signalements) {
            Signalement enregistre = signalementService.enregistrerAvecReference(signalement);
            historiqueDemo(enregistre, agent);
        }
        log.info("Donnees de demonstration creees : compte '{}' et {} signalements", USERNAME_AGENT_DEMO, NOMBRE_SIGNALEMENTS_DEMO);
    }

    // Historique plausible : prise en charge quelques heures apres le depot,
    // puis cloture a la date de resolution (ou quelques jours plus tard).
    private void historiqueDemo(Signalement s, UtilisateurAdmin agent) {
        if (s.getStatut() == StatutSignalement.NOUVEAU) {
            return;
        }
        String auteur = s.getAgentAssigne() != null ? agent.getNomAffiche() : "Administrateur";
        LocalDateTime priseEnCharge = s.getDateCreation().plusHours(6);
        historiqueStatutRepository.save(HistoriqueStatut.builder().signalement(s)
                .ancienStatut(StatutSignalement.NOUVEAU).nouveauStatut(StatutSignalement.EN_COURS)
                .date(priseEnCharge).auteur(auteur).build());
        if (s.isCloture()) {
            LocalDateTime cloture = s.getDateResolution() != null ? s.getDateResolution() : priseEnCharge.plusDays(3);
            historiqueStatutRepository.save(HistoriqueStatut.builder().signalement(s)
                    .ancienStatut(StatutSignalement.EN_COURS).nouveauStatut(s.getStatut())
                    .date(cloture.isBefore(priseEnCharge) ? priseEnCharge : cloture).auteur(auteur).build());
        }
    }

    // Communes d'exemple autour de Thiaroye-sur-Mer, pour montrer le
    // cloisonnement et les statistiques du super-administrateur. Chacune est
    // creee une seule fois (reperee par son code), avec ses categories par
    // defaut, un administrateur et quelques signalements. Mbao est creee
    // desactivee, pour montrer l'effet de la desactivation.
    // Coordonnees approximatives (donnees de demonstration).
    private static final List<Object[]> COMMUNES_DEMO = List.of(
            // nom, code, active, identifiant admin, latitude, longitude, nb signalements
            new Object[]{"Thiaroye Gare", "THIAROYE-GARE", true, "admin.thiaroyegare", 14.7575, -17.3790, 12},
            new Object[]{"Diamaguène Sicap Mbao", "DIAMAGUENE-SICAP-MBAO", true, "admin.diamaguene", 14.7470, -17.3450, 8},
            new Object[]{"Yeumbeul Nord", "YEUMBEUL-NORD", true, "admin.yeumbeul", 14.7800, -17.3480, 6},
            new Object[]{"Mbao", "MBAO", false, "admin.mbao", 14.7330, -17.3200, 3});

    private void creerCommunesDemo() {
        Random aleatoire = new Random(2027);
        for (Object[] c : COMMUNES_DEMO) {
            String code = (String) c[1];
            if (communeRepository.findByCode(code).isPresent()) {
                continue;
            }
            Commune commune = communeRepository.save(Commune.builder()
                    .nom((String) c[0]).code(code).actif((Boolean) c[2]).build());
            communeService.initialiserCategories(commune);

            UtilisateurAdmin admin = utilisateurAdminRepository.existsByUsername((String) c[3]) ? null
                    : utilisateurAdminRepository.save(UtilisateurAdmin.builder()
                            .username((String) c[3])
                            .password(passwordEncoder.encode(agentPassword))
                            .nomComplet("Administrateur " + commune.getNom())
                            .role(Role.ADMIN)
                            .commune(commune)
                            .build());

            List<Categorie> categories = categorieRepository.findByCommuneIdOrderByNomAsc(commune.getId());
            LocalDateTime maintenant = LocalDateTime.now();
            List<Signalement> signalements = new ArrayList<>();
            for (int i = 0; i < (Integer) c[6]; i++) {
                Categorie categorie = categories.get(aleatoire.nextInt(categories.size()));
                List<String> titres = TITRES.getOrDefault(categorie.getNom(), List.of("Probleme constate dans le quartier"));
                int ageJours = aleatoire.nextInt(200);
                LocalDateTime dateCreation = maintenant.minusDays(ageJours).minusHours(aleatoire.nextInt(24));
                StatutSignalement statut = statutDemo(ageJours, aleatoire);
                Signalement s = Signalement.builder()
                        .titre(titres.get(aleatoire.nextInt(titres.size())))
                        .description("Signalement de demonstration a " + commune.getNom() + ".")
                        .localisation(commune.getNom() + ", quartier " + (1 + aleatoire.nextInt(5)))
                        .latitude((Double) c[4] + (aleatoire.nextDouble() - 0.5) * 0.012)
                        .longitude((Double) c[5] + (aleatoire.nextDouble() - 0.5) * 0.012)
                        .categorie(categorie)
                        .commune(commune)
                        .precisionCategorie(categorie.isAutre()
                                ? PRECISIONS_AUTRE.get(aleatoire.nextInt(PRECISIONS_AUTRE.size())) : null)
                        .statut(statut)
                        .anonyme(true)
                        .dateCreation(dateCreation)
                        .build();
                if (statut == StatutSignalement.RESOLU) {
                    LocalDateTime resolution = dateCreation.plusDays(1 + aleatoire.nextInt(20));
                    s.setDateResolution(resolution.isAfter(maintenant) ? maintenant : resolution);
                    s.setReponseAdmin("Intervention realisee par les services municipaux.");
                } else if (statut == StatutSignalement.REJETE) {
                    s.setReponseAdmin("Ce probleme ne releve pas de la competence de la commune.");
                } else if (statut == StatutSignalement.EN_COURS) {
                    s.setReponseAdmin("Une equipe a ete mandatee, intervention prevue prochainement.");
                }
                signalements.add(s);
            }
            signalements.sort(Comparator.comparing(Signalement::getDateCreation));
            for (Signalement s : signalements) {
                Signalement enregistre = signalementService.enregistrerAvecReference(s);
                if (admin != null) {
                    historiqueDemo(enregistre, admin);
                }
            }
            log.info("Commune de demonstration creee : {} ({} signalements, admin '{}')",
                    commune.getNom(), signalements.size(), c[3]);
        }
    }

    private StatutSignalement statutDemo(int ageJours, Random aleatoire) {
        int tirage = aleatoire.nextInt(100);
        if (ageJours < 20) {
            return tirage < 60 ? StatutSignalement.NOUVEAU : StatutSignalement.EN_COURS;
        }
        if (tirage < 65) {
            return StatutSignalement.RESOLU;
        }
        if (tirage < 80) {
            return StatutSignalement.EN_COURS;
        }
        return tirage < 90 ? StatutSignalement.REJETE : StatutSignalement.NOUVEAU;
    }
}
