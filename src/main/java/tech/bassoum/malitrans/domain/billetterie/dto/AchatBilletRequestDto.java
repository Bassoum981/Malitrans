package tech.bassoum.malitrans.domain.billetterie.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Vente d'un billet à bord par le receveur (paiement en espèces, règle R6).
 */
public record AchatBilletRequestDto(
        // Optionnel : rattache le billet au compte du passager s'il en a un
        Long passagerId,

        @NotNull(message = "Le trajet est obligatoire")
        Long affectationId
) {}
