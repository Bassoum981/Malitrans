package tech.bassoum.malitrans.domain.utilisateur.dto;

import lombok.Builder;
import lombok.Data;
import tech.bassoum.malitrans.domain.utilisateur.enums.RoleUtilisateur;
import tech.bassoum.malitrans.domain.utilisateur.enums.StatutUtilisateur;

@Data
@Builder
public class ControleurResponseDto {
    private Long id;
    private String nom;
    private String prenom;
    private String email;
    private String telephone;
    private String matricule;
    private String zone;
    private String photo;
    private StatutUtilisateur statut;
    private RoleUtilisateur role;
}