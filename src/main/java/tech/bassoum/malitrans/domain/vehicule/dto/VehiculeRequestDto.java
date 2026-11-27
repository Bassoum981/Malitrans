package tech.bassoum.malitrans.domain.vehicule.dto;

import jakarta.validation.constraints.*;
import tech.bassoum.malitrans.domain.vehicule.enums.StatutVehicule;

public record VehiculeRequestDto(
        @Size(max = 30) String numeroBus,

        @NotBlank(message = "L'immatriculation est obligatoire")
        @Size(max = 30) String immatriculation,

        @Size(max = 60) String marque,
        @Size(max = 60) String modele,

        @Min(value = 1950, message = "Année invalide") @Max(value = 2100, message = "Année invalide")
        Integer annee,

        @NotNull(message = "La capacité assise est obligatoire")
        @PositiveOrZero Integer capaciteAssise,

        @NotNull(message = "La capacité debout est obligatoire")
        @PositiveOrZero Integer capaciteDebout,

        @PositiveOrZero Double kilometrage,
        @PositiveOrZero Double carburant,

        @NotNull(message = "L'état du véhicule est obligatoire")
        StatutVehicule etat,

        Boolean gpsActif
) {}
