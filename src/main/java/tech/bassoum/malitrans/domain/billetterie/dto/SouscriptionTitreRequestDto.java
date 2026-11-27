package tech.bassoum.malitrans.domain.billetterie.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Vente ou renouvellement d'un abonnement en agence par le caissier (règle R9), en espèces.
 */
public record SouscriptionTitreRequestDto(
        @NotNull(message = "L'identifiant du passager est obligatoire")
        Long passagerId
) {}
