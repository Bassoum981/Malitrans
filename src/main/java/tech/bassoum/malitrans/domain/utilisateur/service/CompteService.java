package tech.bassoum.malitrans.domain.utilisateur.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.utilisateur.dto.StatutCompteResponseDto;
import tech.bassoum.malitrans.domain.utilisateur.enums.StatutUtilisateur;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;
import tech.bassoum.malitrans.domain.utilisateur.repository.UtilisateurRepository;
import tech.bassoum.malitrans.shared.exception.BusinessException;
import tech.bassoum.malitrans.shared.exception.ResourceNotFoundException;

import java.util.Objects;

/**
 * Suspension / réactivation de n'importe quel compte. Un compte suspendu ne peut plus se connecter
 * et ses tokens en cours sont refusés (contrôle dans JwtAuthenticationFilter).
 */
@Service
@RequiredArgsConstructor
public class CompteService {

    private final UtilisateurRepository utilisateurRepository;

    @Transactional
    public StatutCompteResponseDto suspendre(Long id, Utilisateur admin) {
        if (Objects.equals(id, admin.getId())) {
            throw new BusinessException("Vous ne pouvez pas suspendre votre propre compte.");
        }
        Utilisateur u = trouver(id);
        if (u.getStatut() == StatutUtilisateur.SUSPENDU) {
            throw new BusinessException("Ce compte est déjà suspendu.");
        }
        u.setStatut(StatutUtilisateur.SUSPENDU);
        return toDto(utilisateurRepository.save(u));
    }

    @Transactional
    public StatutCompteResponseDto reactiver(Long id) {
        Utilisateur u = trouver(id);
        if (u.getStatut() == StatutUtilisateur.ACTIF) {
            throw new BusinessException("Ce compte est déjà actif.");
        }
        u.setStatut(StatutUtilisateur.ACTIF);
        return toDto(utilisateurRepository.save(u));
    }

    private Utilisateur trouver(Long id) {
        return utilisateurRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable avec l'ID : " + id));
    }

    private static StatutCompteResponseDto toDto(Utilisateur u) {
        return new StatutCompteResponseDto(u.getId(), u.getEmail(), u.getPrenom() + " " + u.getNom(), u.getRole(), u.getStatut());
    }
}
