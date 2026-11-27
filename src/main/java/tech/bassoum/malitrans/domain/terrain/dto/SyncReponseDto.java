package tech.bassoum.malitrans.domain.terrain.dto;

import tech.bassoum.malitrans.domain.terrain.enums.ResultatSynchro;

import java.util.List;

public record SyncReponseDto(int recus, int crees, int dejaSynchronises, int ignores, int rejetes, int anomalies,
                             List<SyncResultatDto> resultats) {

    public static SyncReponseDto de(List<SyncResultatDto> resultats) {
        return new SyncReponseDto(
                resultats.size(),
                compter(resultats, ResultatSynchro.CREE),
                compter(resultats, ResultatSynchro.DEJA_SYNCHRONISE),
                compter(resultats, ResultatSynchro.IGNORE),
                compter(resultats, ResultatSynchro.REJETE),
                resultats.stream().mapToInt(r -> r.anomalies().size()).sum(),
                resultats);
    }

    private static int compter(List<SyncResultatDto> resultats, ResultatSynchro type) {
        return (int) resultats.stream().filter(r -> r.resultat() == type).count();
    }
}
