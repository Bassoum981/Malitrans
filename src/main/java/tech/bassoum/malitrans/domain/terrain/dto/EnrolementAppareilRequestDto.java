package tech.bassoum.malitrans.domain.terrain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record EnrolementAppareilRequestDto(
        @NotBlank(message = "Le code de l'appareil est obligatoire")
        @Pattern(regexp = "^[A-Z0-9]{2,8}$", message = "Code : 2 à 8 caractères majuscules ou chiffres (ex : P01)")
        String code,

        @Size(max = 100, message = "Le libellé ne doit pas dépasser 100 caractères")
        String libelle,

        @NotBlank(message = "La clé publique est obligatoire")
        @Size(max = 512, message = "Clé publique trop longue")
        String clePublique
) {}
