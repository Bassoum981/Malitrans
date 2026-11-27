package tech.bassoum.malitrans.domain.terrain.dto;

import tech.bassoum.malitrans.domain.exploitation.dto.TrajetResponseDto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Tout ce dont un POS a besoin pour vendre et contrôler sans réseau pendant la journée.
 *
 * @param dernierCompteur dernier compteur de billet synchronisé pour cet appareil (reprise de numérotation)
 */
public record DonneesEmbarqueesDto(
        LocalDateTime genereLe,
        LocalDate date,
        String appareilCode,
        long dernierCompteur,
        String clePubliqueServeur,
        long toleranceAvantDepartMinutes,
        long delaiTransfertMinutes,
        List<TrajetResponseDto> trajets,
        List<CleAppareilDto> appareils,
        List<String> abonnementsSuspendus
) {
    public record CleAppareilDto(String code, String clePublique) {}
}
