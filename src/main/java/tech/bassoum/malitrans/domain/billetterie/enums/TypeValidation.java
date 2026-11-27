package tech.bassoum.malitrans.domain.billetterie.enums;

public enum TypeValidation {
    /** Abonné scanné à la montée. */
    MONTEE_ABONNE,
    /** Billet d'un trajet interrompu accepté sur le trajet suivant de la même ligne (règle R4). */
    TRANSFERT_BILLET
}
