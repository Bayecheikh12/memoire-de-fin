package com.snsecurity.dto;

import java.util.List;

import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

// Objet qui recoit les donnees brutes du formulaire citoyen. Les champs
// declarant (nom/email/telephone) sont volontairement non annotes @NotBlank
// car ils ne sont obligatoires QUE si anonyme = false. Cette regle croisee
// ne peut pas s'exprimer avec une simple annotation de champ : elle est
// verifiee dans SignalementController (erreur de formulaire) puis re-imposee
// dans SignalementService (defense en profondeur cote serveur).
@Getter
@Setter
public class SignalementDTO {

    @NotBlank(message = "Le titre est obligatoire")
    @Size(max = 150, message = "Le titre ne peut pas depasser 150 caracteres")
    private String titre;

    @NotBlank(message = "La description est obligatoire")
    @Size(max = 5000, message = "La description ne peut pas depasser 5000 caracteres")
    private String description;

    @NotBlank(message = "La localisation est obligatoire")
    @Size(max = 255, message = "La localisation ne peut pas depasser 255 caracteres")
    private String localisation;

    // Commune choisie dans le formulaire : sert a filtrer la liste des
    // categories. La commune enregistree est toujours celle de la categorie
    // (SignalementService refuse une categorie d'une autre commune).
    private Long communeId;

    @NotNull(message = "Veuillez choisir une categorie")
    private Long categorieId;

    // Obligatoire seulement si la categorie choisie est "Autre" : regle
    // croisee verifiee dans SignalementController et SignalementService.
    @Size(max = 100, message = "La precision ne peut pas depasser 100 caracteres")
    private String precisionCategorie;

    private boolean anonyme;

    @Size(max = 100, message = "Le nom ne peut pas depasser 100 caracteres")
    private String nomDeclarant;

    @Email(message = "Adresse email invalide")
    @Size(max = 150, message = "L’e-mail ne peut pas depasser 150 caracteres")
    private String emailDeclarant;

    @Size(max = 20, message = "Le numero de telephone ne peut pas depasser 20 caracteres")
    private String telephoneDeclarant;

    // Position choisie sur la carte (facultative, renseignee par carte-formulaire.js)
    @DecimalMin(value = "-90.0", message = "Latitude invalide")
    @DecimalMax(value = "90.0", message = "Latitude invalide")
    private Double latitude;

    @DecimalMin(value = "-180.0", message = "Longitude invalide")
    @DecimalMax(value = "180.0", message = "Longitude invalide")
    private Double longitude;

    private List<MultipartFile> fichiers;
}
