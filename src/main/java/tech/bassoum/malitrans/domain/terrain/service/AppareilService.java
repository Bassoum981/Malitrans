package tech.bassoum.malitrans.domain.terrain.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.terrain.dto.AppareilResponseDto;
import tech.bassoum.malitrans.domain.terrain.dto.EnrolementAppareilRequestDto;
import tech.bassoum.malitrans.domain.terrain.model.Appareil;
import tech.bassoum.malitrans.domain.terrain.repository.AppareilRepository;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;
import tech.bassoum.malitrans.shared.exception.BusinessException;
import tech.bassoum.malitrans.shared.exception.ResourceNotFoundException;
import tech.bassoum.malitrans.shared.security.SignatureService;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AppareilService {

    private final Clock clock;
    private final AppareilRepository appareilRepository;
    private final SignatureService signatureService;

    @Transactional
    public AppareilResponseDto enroler(EnrolementAppareilRequestDto request, Utilisateur admin) {
        if (appareilRepository.existsByCode(request.code())) {
            throw new BusinessException("Un appareil porte déjà le code " + request.code() + ".");
        }
        String cle = request.clePublique().trim();
        if (!signatureService.estClePubliqueValide(cle)) {
            throw new BusinessException("Clé publique invalide : une clé Ed25519 encodée en Base64 (X.509) est attendue.");
        }
        Appareil appareil = appareilRepository.save(Appareil.builder()
                .code(request.code())
                .libelle(request.libelle())
                .clePublique(cle)
                .actif(true)
                .enroleLe(LocalDateTime.now(clock))
                .enrolePar(admin)
                .build());
        return toDto(appareil);
    }

    /** Appareil perdu ou volé : ses ventes postérieures à la révocation seront rejetées. */
    @Transactional
    public AppareilResponseDto revoquer(Long id) {
        Appareil appareil = appareilRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appareil introuvable avec l'ID : " + id));
        if (!appareil.getActif()) {
            throw new BusinessException("Cet appareil est déjà révoqué.");
        }
        appareil.setActif(false);
        appareil.setRevoqueLe(LocalDateTime.now(clock));
        return toDto(appareilRepository.save(appareil));
    }

    @Transactional(readOnly = true)
    public List<AppareilResponseDto> lister() {
        return appareilRepository.findAllByOrderByCode().stream().map(AppareilService::toDto).toList();
    }

    static AppareilResponseDto toDto(Appareil a) {
        return new AppareilResponseDto(a.getId(), a.getCode(), a.getLibelle(), a.getClePublique(), a.getActif(),
                a.getEnroleLe(), a.getRevoqueLe(), a.getDernierCompteur());
    }
}
