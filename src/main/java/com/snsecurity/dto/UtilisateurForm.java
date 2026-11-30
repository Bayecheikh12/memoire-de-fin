package com.snsecurity.dto;

import java.util.HashSet;
import java.util.Set;

import com.snsecurity.model.Role;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

// Le mot de passe n'est pas @NotBlank : obligatoire a la creation, mais
// facultatif en modification (vide = inchange). Cette regle depend du
// contexte, elle est donc verifiee dans AdminUtilisateurController.
@Getter
@Setter
public class UtilisateurForm {

    @NotBlank(message = "L’identifiant est obligatoire")
    @Size(min = 3, max = 50, message = "L’identifiant doit faire entre 3 et 50 caracteres")
    @Pattern(regexp = "[a-zA-Z0-9._-]+", message = "Lettres, chiffres, point, tiret et underscore uniquement")
    private String username;

    @NotBlank(message = "Le nom complet est obligatoire")
    @Size(max = 100, message = "Le nom ne peut pas depasser 100 caracteres")
    private String nomComplet;

    @Email(message = "Adresse email invalide")
    @Size(max = 150, message = "L’e-mail ne peut pas depasser 150 caracteres")
    private String email;

    @Size(max = 72, message = "Le mot de passe ne peut pas depasser 72 caracteres")
    private String motDePasse;

    @NotNull(message = "Veuillez choisir un role")
    private Role role = Role.AGENT;

    private Set<Long> categorieIds = new HashSet<>();
}
