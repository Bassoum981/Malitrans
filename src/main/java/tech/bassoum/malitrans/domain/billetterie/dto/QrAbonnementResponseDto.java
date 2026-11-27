package tech.bassoum.malitrans.domain.billetterie.dto;

import java.time.LocalDateTime;

/** QR signé d'un abonnement, à afficher dans l'app usager et à rafraîchir avant expiration. */
public record QrAbonnementResponseDto(String codeTitre, Long passagerId, String qrCode, LocalDateTime expireLe) {}
