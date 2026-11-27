package tech.bassoum.malitrans.domain.vehicule.dto;

import jakarta.validation.constraints.NotNull;
import tech.bassoum.malitrans.domain.vehicule.enums.StatutVehicule;

public record EtatVehiculeRequestDto(
        @NotNull(message = "L'état est obligatoire")
        StatutVehicule etat
) {}
