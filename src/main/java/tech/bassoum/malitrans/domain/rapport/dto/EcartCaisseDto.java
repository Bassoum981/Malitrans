package tech.bassoum.malitrans.domain.rapport.dto;

import java.time.LocalDateTime;

public record EcartCaisseDto(
        Long serviceId,
        Long receveurId,
        String receveurNomComplet,
        LocalDateTime dateVersement,
        double montantAttendu,
        double montantRemis,
        double ecart,
        String commentaire,
        String recuParNomComplet
) {}
