package tech.bassoum.malitrans.domain.utilisateur.service;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.utilisateur.dto.ControleurRequestDto;
import tech.bassoum.malitrans.domain.utilisateur.dto.ControleurResponseDto;
import tech.bassoum.malitrans.domain.utilisateur.enums.RoleUtilisateur;
import tech.bassoum.malitrans.domain.utilisateur.enums.StatutUtilisateur;
import tech.bassoum.malitrans.domain.utilisateur.model.Controleur;
import tech.bassoum.malitrans.domain.utilisateur.repository.ControleurRepository;
import tech.bassoum.malitrans.domain.utilisateur.repository.UtilisateurRepository;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class ControleurService {

    private final ControleurRepository controleurRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final PasswordEncoder passwordEncoder;

    public ControleurResponseDto creerControleur(ControleurRequestDto dto) {
        if (utilisateurRepository.existsByEmail(dto.getEmail().trim())) {
            throw new IllegalArgumentException("Un utilisateur avec cet email existe déjà.");
        }

        String matricule = (dto.getMatricule() != null && !dto.getMatricule().isBlank())
                ? dto.getMatricule().trim()
                : "CTRL-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        Controleur controleur = Controleur.builder()
                .nom(dto.getNom().trim())
                .prenom(dto.getPrenom().trim())
                .email(dto.getEmail().trim().toLowerCase())
                .telephone(dto.getTelephone().trim())
                .motDePasse(passwordEncoder.encode(dto.getMotDePasse()))
                .matricule(matricule)
                .zone(dto.getZone().trim())
                .photo(dto.getPhoto())
                .statut(StatutUtilisateur.ACTIF)
                .role(RoleUtilisateur.ROLE_CONTROLEUR)
                .build();

        return toDto(controleurRepository.save(controleur));
    }

    @Transactional(readOnly = true)
    public List<ControleurResponseDto> listerTous() {
        return controleurRepository.findAll()
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public ControleurResponseDto recupererParId(Long id) {
        Controleur controleur = controleurRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Contrôleur introuvable avec l'ID : " + id));
        return toDto(controleur);
    }

    public ControleurResponseDto modifierControleur(Long id, ControleurRequestDto dto) {
        Controleur controleur = controleurRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Contrôleur introuvable avec l'ID : " + id));

        controleur.setNom(dto.getNom().trim());
        controleur.setPrenom(dto.getPrenom().trim());
        controleur.setEmail(dto.getEmail().trim().toLowerCase());
        controleur.setTelephone(dto.getTelephone().trim());
        controleur.setZone(dto.getZone().trim());

        if (dto.getMatricule() != null && !dto.getMatricule().isBlank()) {
            controleur.setMatricule(dto.getMatricule().trim());
        }
        if (dto.getPhoto() != null) {
            controleur.setPhoto(dto.getPhoto());
        }
        if (dto.getMotDePasse() != null && !dto.getMotDePasse().isBlank()) {
            controleur.setMotDePasse(passwordEncoder.encode(dto.getMotDePasse()));
        }

        return toDto(controleurRepository.save(controleur));
    }

    public void supprimerControleur(Long id) {
        if (!controleurRepository.existsById(id)) {
            throw new EntityNotFoundException("Contrôleur introuvable avec l'ID : " + id);
        }
        controleurRepository.deleteById(id);
    }

    private ControleurResponseDto toDto(Controleur c) {
        return ControleurResponseDto.builder()
                .id(c.getId())
                .nom(c.getNom())
                .prenom(c.getPrenom())
                .email(c.getEmail())
                .telephone(c.getTelephone())
                .matricule(c.getMatricule())
                .zone(c.getZone())
                .photo(c.getPhoto())
                .statut(c.getStatut())
                .role(c.getRole())
                .build();
    }
}