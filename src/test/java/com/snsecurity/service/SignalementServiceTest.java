package com.snsecurity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.snsecurity.dto.SignalementDTO;
import com.snsecurity.exception.AccesRefuseException;
import com.snsecurity.exception.ResourceNotFoundException;
import com.snsecurity.model.Categorie;
import com.snsecurity.model.Signalement;
import com.snsecurity.model.StatutSignalement;
import com.snsecurity.model.UtilisateurAdmin;
import com.snsecurity.repository.CategorieRepository;
import com.snsecurity.repository.SignalementRepository;
import com.snsecurity.repository.UtilisateurAdminRepository;

@ExtendWith(MockitoExtension.class)
class SignalementServiceTest {

    @Mock
    private SignalementRepository signalementRepository;

    @Mock
    private CategorieRepository categorieRepository;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private UtilisateurAdminRepository utilisateurAdminRepository;

    @Mock
    private org.springframework.context.ApplicationEventPublisher evenements;

    @Mock
    private com.snsecurity.repository.HistoriqueStatutRepository historiqueStatutRepository;

    private SignalementService signalementService;

    private Categorie categorieVoirie;

    // Depot toujours fait depuis un compte citoyen (obligatoire)
    private com.snsecurity.model.Citoyen citoyen;

    @BeforeEach
    void setUp() {
        signalementService = new SignalementService(signalementRepository, categorieRepository, fileStorageService, utilisateurAdminRepository, evenements, historiqueStatutRepository);
        categorieVoirie = Categorie.builder().id(1L).nom("Voirie")
                .commune(com.snsecurity.model.Commune.builder().id(1L).nom("Thiaroye-sur-Mer").code("THIAROYE-SUR-MER").build())
                .build();
        citoyen = com.snsecurity.model.Citoyen.builder().id(5L).prenom("Awa").nom("Diop")
                .telephone("771234567").email("awa.diop@example.com")
                .commune(categorieVoirie.getCommune()).build();
    }

    @Test
    void creer_sansCompteCitoyen_estRefuse() {
        assertThatThrownBy(() -> signalementService.creer(dtoDeBase(), null))
                .isInstanceOf(AccesRefuseException.class);
    }

    @Test
    void creer_nonAnonyme_prendLesCoordonneesDuCompte_pasDuFormulaire() {
        simulerSauvegardeAvecIdAutoIncremente();
        when(categorieRepository.findById(1L)).thenReturn(Optional.of(categorieVoirie));
        when(fileStorageService.stocker(any())).thenReturn(List.of());
        SignalementDTO dto = dtoDeBase();
        dto.setAnonyme(false);
        // Formulaire trafique pour usurper l'identite d'un autre citoyen
        dto.setNomDeclarant("Usurpateur");
        dto.setTelephoneDeclarant("700000000");

        Signalement resultat = signalementService.creer(dto, citoyen);

        assertThat(resultat.getCitoyen()).isSameAs(citoyen);
        assertThat(resultat.getNomDeclarant()).isEqualTo("Awa Diop");
        assertThat(resultat.getTelephoneDeclarant()).isEqualTo("771234567");
    }

    @Test
    void creer_anonyme_resteLieAuCompte_maisDeclarantMasque() {
        simulerSauvegardeAvecIdAutoIncremente();
        when(categorieRepository.findById(1L)).thenReturn(Optional.of(categorieVoirie));
        when(fileStorageService.stocker(any())).thenReturn(List.of());
        SignalementDTO dto = dtoDeBase();
        dto.setAnonyme(true);

        Signalement resultat = signalementService.creer(dto, citoyen);
        com.snsecurity.dto.DeclarantVue vue = SignalementService.declarant(resultat);

        assertThat(resultat.getCitoyen()).isSameAs(citoyen);
        assertThat(vue.isAnonyme()).isTrue();
        assertThat(vue.getLibelle()).isEqualTo("Citoyen anonyme");
        assertThat(vue.getNom()).isNull();
        assertThat(vue.getTelephone()).isNull();
        assertThat(vue.getEmail()).isNull();
    }

    @Test
    void declarant_masqueMemeSiLEntiteContientDesCoordonnees() {
        // Donnee incoherente (ancienne base, saisie manuelle) : le masquage
        // ne depend que du booleen anonyme, pas du contenu des colonnes.
        Signalement s = Signalement.builder().anonyme(true).nomDeclarant("Awa Diop")
                .telephoneDeclarant("771234567").emailDeclarant("awa.diop@example.com").citoyen(citoyen).build();

        com.snsecurity.dto.DeclarantVue vue = SignalementService.declarant(s);

        assertThat(vue.getLibelle()).isEqualTo("Citoyen anonyme");
        assertThat(vue.getNom()).isNull();
        assertThat(vue.getTelephone()).isNull();
        assertThat(vue.getEmail()).isNull();
    }

    // Simule le comportement reel de la base : le premier save() pose
    // l'id (IDENTITY/auto-increment) ; le second (avec la reference)
    // ne fait que confirmer la meme entite. Appele uniquement par les tests
    // qui atteignent reellement la sauvegarde (pas par celui qui echoue
    // plus tot sur une categorie introuvable).
    private void simulerSauvegardeAvecIdAutoIncremente() {
        when(signalementRepository.save(any(Signalement.class))).thenAnswer(invocation -> {
            Signalement signalement = invocation.getArgument(0);
            if (signalement.getId() == null) {
                signalement.setId(42L);
            }
            return signalement;
        });
    }

    private SignalementDTO dtoDeBase() {
        SignalementDTO dto = new SignalementDTO();
        dto.setTitre("Nid de poule dangereux");
        dto.setDescription("Description detaillee du probleme");
        dto.setLocalisation("Thiaroye-sur-Mer, secteur 3");
        dto.setCategorieId(1L);
        return dto;
    }

    @Test
    void creer_genereUneReferenceNumeroteeDansLAnnee() {
        simulerSauvegardeAvecIdAutoIncremente();
        // 41 signalements deja crees cette annee : le nouveau porte le numero 042
        when(signalementRepository.countByDateCreationGreaterThanEqualAndDateCreationLessThan(any(), any()))
                .thenReturn(41L);
        when(categorieRepository.findById(1L)).thenReturn(Optional.of(categorieVoirie));
        when(fileStorageService.stocker(any())).thenReturn(List.of());
        SignalementDTO dto = dtoDeBase();
        dto.setAnonyme(true);

        Signalement resultat = signalementService.creer(dto, citoyen);

        int anneeEnCours = LocalDate.now().getYear();
        assertThat(resultat.getReference()).isEqualTo("042/" + anneeEnCours);
    }

    @Test
    void creer_signalementNonAnonyme_conserveLesCoordonneesDuDeclarant() {
        simulerSauvegardeAvecIdAutoIncremente();
        when(categorieRepository.findById(1L)).thenReturn(Optional.of(categorieVoirie));
        when(fileStorageService.stocker(any())).thenReturn(List.of());
        SignalementDTO dto = dtoDeBase();
        dto.setAnonyme(false);
        dto.setNomDeclarant("Awa Diop");
        dto.setEmailDeclarant("awa.diop@example.com");

        Signalement resultat = signalementService.creer(dto, citoyen);

        assertThat(resultat.getNomDeclarant()).isEqualTo("Awa Diop");
        assertThat(resultat.getEmailDeclarant()).isEqualTo("awa.diop@example.com");
    }

    @Test
    void creer_signalementAnonyme_nEnregistreJamaisDeCoordonnees() {
        simulerSauvegardeAvecIdAutoIncremente();
        when(categorieRepository.findById(1L)).thenReturn(Optional.of(categorieVoirie));
        when(fileStorageService.stocker(any())).thenReturn(List.of());
        // Meme si le DTO contient des coordonnees (formulaire trafique,
        // bug front-end...), le service ne doit jamais les persister
        // lorsque anonyme = true : c'est la garantie de defense en
        // profondeur testee ici.
        SignalementDTO dto = dtoDeBase();
        dto.setAnonyme(true);
        dto.setNomDeclarant("Quelqu'un");
        dto.setEmailDeclarant("quelquun@example.com");
        dto.setTelephoneDeclarant("770000000");

        Signalement resultat = signalementService.creer(dto, citoyen);

        assertThat(resultat.isAnonyme()).isTrue();
        assertThat(resultat.getNomDeclarant()).isNull();
        assertThat(resultat.getEmailDeclarant()).isNull();
        assertThat(resultat.getTelephoneDeclarant()).isNull();
    }

    @Test
    void creer_categorieInexistante_lanceResourceNotFoundException() {
        when(categorieRepository.findById(99L)).thenReturn(Optional.empty());
        SignalementDTO dto = dtoDeBase();
        dto.setCategorieId(99L);

        assertThatThrownBy(() -> signalementService.creer(dto, citoyen))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void changerStatut_clotureSansMotif_estRefusee() {
        Signalement signalement = Signalement.builder().id(7L).categorie(categorieVoirie)
                .statut(StatutSignalement.EN_COURS).build();
        when(signalementRepository.findById(7L)).thenReturn(Optional.of(signalement));

        assertThatThrownBy(() -> signalementService.changerStatut(7L, StatutSignalement.REJETE, "  ", Perimetre.global()))
                .isInstanceOf(com.snsecurity.exception.RegleMetierException.class);
        assertThat(signalement.getStatut()).isEqualTo(StatutSignalement.EN_COURS);
    }

    @Test
    void signalementOuvertDepuisPlusDe21Jours_estEnRetard() {
        Signalement ancien = Signalement.builder().statut(StatutSignalement.EN_COURS)
                .dateCreation(java.time.LocalDateTime.now().minusDays(22)).build();
        Signalement recent = Signalement.builder().statut(StatutSignalement.NOUVEAU)
                .dateCreation(java.time.LocalDateTime.now().minusDays(5)).build();
        Signalement clos = Signalement.builder().statut(StatutSignalement.RESOLU)
                .dateCreation(java.time.LocalDateTime.now().minusDays(40)).build();

        assertThat(ancien.isEnRetard()).isTrue();
        assertThat(recent.isEnRetard()).isFalse();
        assertThat(clos.isEnRetard()).isFalse();
        assertThat(recent.getDateEcheance()).isEqualTo(recent.getDateCreation().plusDays(21));
    }

    @Test
    void changerStatut_versResolu_poseLaDateDeResolution() {
        Signalement signalement = Signalement.builder().id(7L).categorie(categorieVoirie)
                .statut(StatutSignalement.EN_COURS).build();
        when(signalementRepository.findById(7L)).thenReturn(Optional.of(signalement));
        when(signalementRepository.save(any(Signalement.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Signalement resultat = signalementService.changerStatut(7L, StatutSignalement.RESOLU, "Repare", Perimetre.global());

        assertThat(resultat.getStatut()).isEqualTo(StatutSignalement.RESOLU);
        assertThat(resultat.getDateResolution()).isNotNull();
    }

    @Test
    void trouverParId_agentHorsPerimetre_lanceAccesRefuseException() {
        Signalement signalement = Signalement.builder().id(7L).categorie(categorieVoirie).build();
        when(signalementRepository.findById(7L)).thenReturn(Optional.of(signalement));
        // Agent rattache a la seule categorie 2 : la categorie 1 (voirie) lui est etrangere
        Perimetre perimetreAgent = Perimetre.agent(5L, Set.of(2L));

        assertThatThrownBy(() -> signalementService.trouverParId(7L, perimetreAgent))
                .isInstanceOf(AccesRefuseException.class);
    }

    @Test
    void trouverParId_agentAssigne_aAccesMemeHorsDeSesCategories() {
        UtilisateurAdmin agent = UtilisateurAdmin.builder().id(5L).username("agent").build();
        Signalement signalement = Signalement.builder().id(7L).categorie(categorieVoirie).agentAssigne(agent).build();
        when(signalementRepository.findById(7L)).thenReturn(Optional.of(signalement));

        Signalement resultat = signalementService.trouverParId(7L, Perimetre.agent(5L, Set.of(2L)));

        assertThat(resultat).isSameAs(signalement);
    }

    // --- Notifications par e-mail -------------------------------------

    @Test
    void creer_avecEmail_publieUneNotificationDeReception() {
        simulerSauvegardeAvecIdAutoIncremente();
        when(categorieRepository.findById(1L)).thenReturn(Optional.of(categorieVoirie));
        when(fileStorageService.stocker(any())).thenReturn(List.of());
        SignalementDTO dto = dtoDeBase();
        dto.setAnonyme(false);
        dto.setNomDeclarant("Awa Diop");
        dto.setEmailDeclarant("awa.diop@example.com");

        signalementService.creer(dto, citoyen);

        org.mockito.ArgumentCaptor<com.snsecurity.notification.NotificationCitoyen> captor =
                org.mockito.ArgumentCaptor.forClass(com.snsecurity.notification.NotificationCitoyen.class);
        org.mockito.Mockito.verify(evenements).publishEvent(captor.capture());
        assertThat(captor.getValue().type()).isEqualTo(com.snsecurity.notification.NotificationCitoyen.Type.RECU);
        assertThat(captor.getValue().email()).isEqualTo("awa.diop@example.com");
    }

    @Test
    void creer_anonyme_neNotifieJamais() {
        simulerSauvegardeAvecIdAutoIncremente();
        when(categorieRepository.findById(1L)).thenReturn(Optional.of(categorieVoirie));
        when(fileStorageService.stocker(any())).thenReturn(List.of());
        SignalementDTO dto = dtoDeBase();
        dto.setAnonyme(true);
        dto.setEmailDeclarant("quelquun@example.com");

        signalementService.creer(dto, citoyen);

        org.mockito.Mockito.verifyNoInteractions(evenements);
    }

    @Test
    void changerStatut_notifieSeulementSiQuelqueChoseChange() {
        Signalement s = Signalement.builder().id(7L).reference("007/2026").titre("Lampadaire")
                .categorie(categorieVoirie).statut(StatutSignalement.NOUVEAU).emailDeclarant("awa.diop@example.com").build();
        when(signalementRepository.findById(7L)).thenReturn(Optional.of(s));
        when(signalementRepository.save(any(Signalement.class))).thenAnswer(i -> i.getArgument(0));

        signalementService.changerStatut(7L, StatutSignalement.RESOLU, "Lampadaire remplace.", Perimetre.global());
        signalementService.changerStatut(7L, StatutSignalement.RESOLU, "Lampadaire remplace.", Perimetre.global());

        org.mockito.ArgumentCaptor<com.snsecurity.notification.NotificationCitoyen> captor =
                org.mockito.ArgumentCaptor.forClass(com.snsecurity.notification.NotificationCitoyen.class);
        org.mockito.Mockito.verify(evenements, org.mockito.Mockito.times(1)).publishEvent(captor.capture());
        assertThat(captor.getValue().statut()).isEqualTo(StatutSignalement.RESOLU.getLibelle());
        assertThat(captor.getValue().reponse()).isEqualTo("Lampadaire remplace.");
    }

    @Test
    void changerStatut_sansMessageAuCitoyen_estRefuse() {
        Signalement signalement = Signalement.builder().id(7L).categorie(categorieVoirie)
                .statut(StatutSignalement.NOUVEAU).build();
        when(signalementRepository.findById(7L)).thenReturn(Optional.of(signalement));

        // Meme pour un passage "En cours", le citoyen doit recevoir un message
        assertThatThrownBy(() -> signalementService.changerStatut(7L, StatutSignalement.EN_COURS, " ", Perimetre.global()))
                .isInstanceOf(com.snsecurity.exception.RegleMetierException.class)
                .hasMessageContaining("message au citoyen");
        assertThat(signalement.getStatut()).isEqualTo(StatutSignalement.NOUVEAU);
    }

    @Test
    void creer_categorieAutreSansPrecision_estRefuse() {
        Categorie autre = Categorie.builder().id(9L).nom(Categorie.NOM_AUTRE).commune(categorieVoirie.getCommune()).build();
        when(categorieRepository.findById(9L)).thenReturn(Optional.of(autre));
        SignalementDTO dto = dtoDeBase();
        dto.setCategorieId(9L);
        dto.setAnonyme(true);
        dto.setPrecisionCategorie("   ");

        assertThatThrownBy(() -> signalementService.creer(dto, citoyen))
                .isInstanceOf(com.snsecurity.exception.RegleMetierException.class);
    }

    @Test
    void creer_precisionIgnoreeSiLaCategorieNestPasAutre() {
        simulerSauvegardeAvecIdAutoIncremente();
        when(categorieRepository.findById(1L)).thenReturn(Optional.of(categorieVoirie));
        when(fileStorageService.stocker(any())).thenReturn(List.of());
        SignalementDTO dto = dtoDeBase();
        dto.setAnonyme(true);
        dto.setPrecisionCategorie("Texte envoye par erreur");

        Signalement resultat = signalementService.creer(dto, citoyen);

        assertThat(resultat.getPrecisionCategorie()).isNull();
        assertThat(resultat.getCategorieAffichee()).isEqualTo("Voirie");
    }

    @Test
    void normaliserReference_accepteLesZerosOubliesEtLesEspaces() {
        assertThat(SignalementService.normaliserReference("1/2026")).isEqualTo("001/2026");
        assertThat(SignalementService.normaliserReference(" 42 / 2026 ")).isEqualTo("042/2026");
        assertThat(SignalementService.normaliserReference("001/2026")).isEqualTo("001/2026");
        assertThat(SignalementService.normaliserReference("1000/2026")).isEqualTo("1000/2026");
    }
}
