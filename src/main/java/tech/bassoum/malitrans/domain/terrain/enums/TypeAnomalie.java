package tech.bassoum.malitrans.domain.terrain.enums;

/**
 * Irrégularités détectées à la synchronisation des terminaux hors ligne (règle R10).
 * Elles n'annulent rien (le passager a voyagé, l'argent a été encaissé) : elles alimentent l'audit.
 */
public enum TypeAnomalie {
    /** Vente horodatée hors de la fenêtre de montée du trajet, ou après son interruption. */
    VENTE_HORS_FENETRE,
    /** Vente sans service receveur ouvert à cet instant (espèces non rattachées à un versement). */
    VENTE_SANS_SERVICE,
    /** Montant encaissé différent du tarif de la ligne. */
    MONTANT_DIFFERENT,
    /** Billet accepté en transfert alors que son trajet n'a pas été interrompu. */
    TRANSFERT_NON_JUSTIFIE,
    /** Billet transféré plusieurs fois (même appareil ou appareils différents). */
    TRANSFERT_MULTIPLE,
    /** Transfert présenté au-delà du délai maximal après l'émission du billet. */
    DELAI_TRANSFERT_DEPASSE,
    /** Transfert vers une autre ligne, un autre jour ou un trajet antérieur. */
    TRANSFERT_HORS_REGLE,
    /** Billet scanné inconnu du serveur (vente pas encore synchronisée) — se résout à sa synchronisation. */
    BILLET_INCONNU,
    /** Billet annulé pourtant accepté à bord. */
    BILLET_ANNULE_UTILISE,
    /** Abonnement suspendu, hors période ou QR expiré au moment de la montée. */
    ABONNEMENT_INVALIDE,
    /** Abonnement présenté plusieurs fois sur le même trajet (partage). */
    ABONNEMENT_DEJA_PRESENTE
}
