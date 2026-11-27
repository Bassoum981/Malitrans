package tech.bassoum.malitrans.domain.terrain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Vente faite hors ligne : le QR signé par l'appareil fait foi (numéro, trajet, ligne, montant, heure). */
public record VenteHorsLigneDto(
        @NotBlank(message = "Le QR du billet est obligatoire")
        @Size(max = 512)
        String qr,

        // Optionnel : compte du passager présenté à l'achat
        Long passagerId
) {}
