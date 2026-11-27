package tech.bassoum.malitrans.domain.billetterie.enums;

/**
 * Un billet est acheté à la montée (règle R1) : il est émis directement VALIDE.
 * ANNULE = correction d'une erreur de vente par contre-écriture (règle R7), jamais une suppression.
 */
public enum StatutBillet {
    VALIDE,
    ANNULE
}
