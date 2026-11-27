package tech.bassoum.malitrans.domain.billetterie.enums;

import java.util.List;

public enum StatutBillet {
    RESERVE,
    VALIDE,
    UTILISE,
    ANNULE;

    /** Statuts qui occupent une place dans le bus (ANNULE libère la place). */
    public static final List<StatutBillet> OCCUPANT_UNE_PLACE = List.of(RESERVE, VALIDE, UTILISE);
}
