package tech.bassoum.malitrans.domain.paiement.enums;

/** Service d'un receveur : OUVERT (vend) → CLOTURE (ne vend plus) → VERSE (espèces remises au caissier). */
public enum StatutService {
    OUVERT,
    CLOTURE,
    VERSE
}
