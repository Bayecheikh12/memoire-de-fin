package com.snsecurity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CommuneForm {

    @NotBlank(message = "Le nom de la commune est obligatoire")
    @Size(max = 100, message = "Le nom ne peut pas depasser 100 caracteres")
    private String nom;

    @NotBlank(message = "Le code est obligatoire")
    @Size(min = 2, max = 30, message = "Le code doit faire entre 2 et 30 caracteres")
    @Pattern(regexp = "[A-Za-z0-9-]+", message = "Lettres, chiffres et tiret uniquement")
    private String code;
}
