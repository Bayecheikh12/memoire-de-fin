package com.snsecurity.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

// Informations modifiables depuis "Mon profil" (le mot de passe a son propre
// formulaire, qui exige l'ancien mot de passe).
@Getter
@Setter
public class ProfilCitoyenForm {

    @NotBlank(message = "Le prénom est obligatoire")
    @Size(max = 100, message = "Le prénom ne peut pas dépasser 100 caractères")
    private String prenom;

    @NotBlank(message = "Le nom est obligatoire")
    @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
    private String nom;

    @NotBlank(message = "Le numéro de téléphone est obligatoire")
    @Pattern(regexp = "\\+?[0-9 .-]{7,20}", message = "Numéro de téléphone invalide")
    private String telephone;

    @Email(message = "Adresse e-mail invalide")
    @Size(max = 150, message = "L’e-mail ne peut pas dépasser 150 caractères")
    private String email;

    @NotNull(message = "Choisissez votre commune")
    private Long communeId;
}
