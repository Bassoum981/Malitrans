package tech.bassoum.malitrans.domain.paiement.dto;

import tech.bassoum.malitrans.domain.paiement.enums.StatutService;

import java.time.LocalDateTime;

/**
 * État d'un service de receveur. Les champs du versement sont null tant que le service n'est pas VERSE.
 *
 * @param nombreVentes   billets valides vendus pendant le service
 * @param montantEncaisse espèces que le receveur doit détenir (hors billets annulés)
 */
public record ServiceReceveurResponseDto(
        Long id,
        Long receveurId,
        String receveurNomComplet,
        LocalDateTime ouvertLe,
        LocalDateTime clotureLe,
        StatutService statut,
        long nombreVentes,
        double montantEncaisse,
        Double montantRemis,
        Double ecart,
        String commentaire,
        String recuParNomComplet,
        LocalDateTime dateVersement
) {}
