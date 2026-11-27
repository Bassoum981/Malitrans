package tech.bassoum.malitrans.domain.terrain.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SyncVentesRequestDto(
        @NotBlank(message = "Le code de l'appareil est obligatoire")
        String appareilCode,

        @NotEmpty(message = "Aucune vente à synchroniser")
        @Size(max = 500, message = "500 ventes maximum par lot")
        List<@Valid VenteHorsLigneDto> ventes
) {}
