package tech.bassoum.malitrans.domain.utilisateur.dto;

import tech.bassoum.malitrans.domain.utilisateur.enums.RoleUtilisateur;
import tech.bassoum.malitrans.domain.utilisateur.enums.StatutUtilisateur;

public record StatutCompteResponseDto(Long id, String email, String nomComplet, RoleUtilisateur role, StatutUtilisateur statut) {}
