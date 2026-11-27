package tech.bassoum.malitrans.domain.terrain.dto;

import tech.bassoum.malitrans.domain.terrain.enums.ResultatSynchro;
import tech.bassoum.malitrans.domain.terrain.enums.TypeAnomalie;

import java.util.List;

/** Résultat d'un élément du lot : la référence est le numéro de billet (ventes) ou l'idLocal (validations). */
public record SyncResultatDto(String reference, ResultatSynchro resultat, List<TypeAnomalie> anomalies, String message) {}
