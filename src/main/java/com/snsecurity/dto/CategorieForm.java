package com.snsecurity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CategorieForm {

    @NotBlank(message = "Le nom est obligatoire")
    @Size(max = 100, message = "Le nom ne peut pas depasser 100 caracteres")
    private String nom;

    @Size(max = 255, message = "La description ne peut pas depasser 255 caracteres")
    private String description;

    // Classe Bootstrap Icons : le motif interdit toute injection de classe CSS arbitraire.
    @NotBlank(message = "Veuillez choisir une icone")
    @Pattern(regexp = "bi-[a-z0-9-]{1,40}", message = "Icone invalide")
    private String icone = "bi-exclamation-circle";
}
