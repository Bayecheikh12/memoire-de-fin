package com.snsecurity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

// Changement de mot de passe du citoyen : l'ancien est exige, pour qu'une
// session laissee ouverte ne suffise pas a prendre le controle du compte.
@Getter
@Setter
public class MotDePasseForm {

    @NotBlank(message = "Saisissez votre mot de passe actuel")
    private String actuel;

    @NotBlank(message = "Saisissez le nouveau mot de passe")
    @Size(min = 8, max = 72, message = "Le mot de passe doit contenir entre 8 et 72 caractères")
    private String nouveau;

    @NotBlank(message = "Confirmez le nouveau mot de passe")
    private String confirmation;
}
