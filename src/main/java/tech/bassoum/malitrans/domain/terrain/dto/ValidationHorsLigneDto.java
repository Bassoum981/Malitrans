package tech.bassoum.malitrans.domain.terrain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Montée contrôlée hors ligne : abonnement scanné ou billet accepté en transfert.
 *
 * @param idLocal identifiant unique généré par l'appareil (clé d'idempotence)
 * @param qr      QR scanné, tel quel (billet ou abonnement)
 */
public record ValidationHorsLigneDto(
        @NotBlank(message = "L'identifiant local est obligatoire")
        @Size(max = 64)
        String idLocal,

        @NotNull(message = "Le trajet est obligatoire")
        Long affectationId,

        @NotNull(message = "La date de validation est obligatoire")
        LocalDateTime dateValidation,

        @NotBlank(message = "Le QR scanné est obligatoire")
        @Size(max = 512)
        String qr
) {}
