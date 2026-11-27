package tech.bassoum.malitrans.domain.paiement.enums;

/**
 * En espèces, l'encaissement est immédiat. Les statuts asynchrones (EN_ATTENTE, ECHOUE)
 * arriveront avec le mobile money. Une vente annulée se lit sur le billet, jamais sur le paiement.
 */
public enum StatutPaiement {
    ENCAISSE
}
