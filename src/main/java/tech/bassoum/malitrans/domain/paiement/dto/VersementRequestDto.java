package tech.bassoum.malitrans.domain.paiement.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record VersementRequestDto(
        @NotNull(message = "Le montant remis est obligatoire")
        @PositiveOrZero(message = "Le montant remis ne peut pas être négatif")
        Double montantRemis,

        // Obligatoire dès qu'il y a un écart
        @Size(max = 500, message = "Le commentaire ne doit pas dépasser 500 caractères")
        String commentaire
) {}
