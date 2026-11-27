package tech.bassoum.malitrans.domain.terrain.enums;

public enum ResultatSynchro {
    /** Élément enregistré (éventuellement avec anomalies). */
    CREE,
    /** Déjà reçu lors d'une synchronisation précédente : aucun effet (idempotence). */
    DEJA_SYNCHRONISE,
    /** Sans effet métier (ex. billet scanné sur son propre trajet). */
    IGNORE,
    /** Refusé : données invalides ou falsifiées (signature, appareil, trajet). */
    REJETE
}
