package com.snsecurity.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class InscriptionCitoyenForm {

    @NotBlank(message = "Le prénom est obligatoire")
    @Size(max = 100, message = "Le prénom ne peut pas dépasser 100 caractères")
    private String prenom;

    @NotBlank(message = "Le nom est obligatoire")
    @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
    private String nom;

    // Espaces, points et tirets acceptes a la saisie ; CitoyenService ne
    // garde que les chiffres (et le + initial).
    @NotBlank(message = "Le numéro de téléphone est obligatoire")
    @Pattern(regexp = "\\+?[0-9 .-]{7,20}", message = "Numéro de téléphone invalide")
    private String telephone;

    @Email(message = "Adresse e-mail invalide")
    @Size(max = 150, message = "L’e-mail ne peut pas dépasser 150 caractères")
    private String email;

    @NotBlank(message = "Le mot de passe est obligatoire")
    @Size(min = 8, max = 72, message = "Le mot de passe doit contenir entre 8 et 72 caractères")
    private String motDePasse;

    @NotBlank(message = "Confirmez le mot de passe")
    private String confirmation;

    @NotNull(message = "Choisissez votre commune")
    private Long communeId;

    // Consentement explicite au traitement des donnees personnelles :
    // sans lui, le compte n'est pas cree.
    @AssertTrue(message = "Vous devez accepter le traitement de vos données pour créer un compte")
    private boolean consentement;
}
