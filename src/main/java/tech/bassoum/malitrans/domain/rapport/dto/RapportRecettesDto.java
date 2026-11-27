package tech.bassoum.malitrans.domain.rapport.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Recettes d'une journée (espèces encaissées, hors billets annulés).
 */
public record RapportRecettesDto(
        LocalDate date,
        double totalEncaisse,
        long nombreBillets,
        double montantBillets,
        long nombreAbonnements,
        double montantAbonnements,
        long nombreBilletsAnnules,
        double montantBilletsAnnules,
        List<RecetteAgentDto> parAgent,
        List<RecetteLigneDto> parLigne
) {
    public record RecetteAgentDto(Long agentId, String agentNomComplet, long nombreBillets, double montantBillets,
                                  long nombreAbonnements, double montantAbonnements, double total) {}

    public record RecetteLigneDto(String ligneNumero, String ligneNom, long nombreBillets, double montant) {}
}
