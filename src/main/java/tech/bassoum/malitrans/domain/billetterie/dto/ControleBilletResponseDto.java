package tech.bassoum.malitrans.domain.billetterie.dto;

/**
 * Résultat du scan d'un billet à bord.
 *
 * @param transfert true si le billet provient d'un trajet interrompu (règle R4)
 */
public record ControleBilletResponseDto(
        boolean transfert,
        String message,
        BilletResponseDto billet
) {}
