package tech.bassoum.malitrans.domain.terrain.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SyncValidationsRequestDto(
        @NotBlank(message = "Le code de l'appareil est obligatoire")
        String appareilCode,

        @NotEmpty(message = "Aucune validation à synchroniser")
        @Size(max = 1000, message = "1000 validations maximum par lot")
        List<@Valid ValidationHorsLigneDto> validations
) {}
