package tech.bassoum.malitrans.domain.paiement.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.billetterie.enums.StatutBillet;
import tech.bassoum.malitrans.domain.paiement.dto.ServiceReceveurResponseDto;
import tech.bassoum.malitrans.domain.paiement.dto.VersementRequestDto;
import tech.bassoum.malitrans.domain.paiement.enums.StatutService;
import tech.bassoum.malitrans.domain.paiement.model.ServiceReceveur;
import tech.bassoum.malitrans.domain.paiement.model.Versement;
import tech.bassoum.malitrans.domain.paiement.repository.PaiementRepository;
import tech.bassoum.malitrans.domain.paiement.repository.ServiceReceveurRepository;
import tech.bassoum.malitrans.domain.paiement.repository.VersementRepository;
import tech.bassoum.malitrans.domain.utilisateur.enums.RoleUtilisateur;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;
import tech.bassoum.malitrans.shared.exception.BusinessException;
import tech.bassoum.malitrans.shared.exception.ResourceNotFoundException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Cycle des espèces d'un receveur (règle R8) : ouverture du service → ventes → clôture → versement au caissier.
 */
@Service
@RequiredArgsConstructor
public class ServiceReceveurService {

    private final Clock clock;
    private final ServiceReceveurRepository serviceRepository;
    private final VersementRepository versementRepository;
    private final PaiementRepository paiementRepository;

    @Transactional
    public ServiceReceveurResponseDto ouvrir(Utilisateur receveur) {
        if (serviceRepository.existsByReceveurIdAndStatut(receveur.getId(), StatutService.OUVERT)) {
            throw new BusinessException("Vous avez déjà un service ouvert : clôturez-le avant d'en ouvrir un nouveau.");
        }
        if (serviceRepository.existsByReceveurIdAndStatut(receveur.getId(), StatutService.CLOTURE)) {
            throw new BusinessException("Votre service précédent n'a pas encore été versé au caissier.");
        }
        ServiceReceveur service = serviceRepository.save(ServiceReceveur.builder()
                .receveur(receveur)
                .ouvertLe(LocalDateTime.now(clock))
                .statut(StatutService.OUVERT)
                .build());
        return toDto(service);
    }

    /** Service ouvert du receveur : obligatoire pour vendre un billet. */
    @Transactional
    public ServiceReceveur exigerServiceOuvert(Utilisateur receveur) {
        return serviceRepository.findFirstByReceveurIdAndStatut(receveur.getId(), StatutService.OUVERT)
                .orElseThrow(() -> new BusinessException("Ouvrez votre service avant de vendre des billets."));
    }

    @Transactional(readOnly = true)
    public ServiceReceveurResponseDto enCours(Utilisateur receveur) {
        ServiceReceveur service = serviceRepository.findFirstByReceveurIdAndStatut(receveur.getId(), StatutService.OUVERT)
                .orElseThrow(() -> new ResourceNotFoundException("Aucun service ouvert."));
        return toDto(service);
    }

    /** Fin de service : le receveur ne peut plus vendre. Un caissier ou un admin peut clôturer à sa place. */
    @Transactional
    public ServiceReceveurResponseDto cloturer(Long serviceId, Utilisateur auteur) {
        ServiceReceveur service = trouver(serviceId);
        verifierProprietaireOuSupervision(service, auteur);

        if (service.getStatut() != StatutService.OUVERT) {
            throw new BusinessException("Ce service est déjà clôturé.");
        }
        service.setStatut(StatutService.CLOTURE);
        service.setClotureLe(LocalDateTime.now(clock));
        return toDto(serviceRepository.save(service));
    }

    /**
     * Le caissier compte les espèces remises. Le montant attendu est calculé par le système ;
     * tout écart doit être justifié par un commentaire.
     */
    @Transactional
    public ServiceReceveurResponseDto enregistrerVersement(Long serviceId, VersementRequestDto request, Utilisateur caissier) {
        ServiceReceveur service = trouver(serviceId);

        if (service.getStatut() == StatutService.OUVERT) {
            throw new BusinessException("Le service doit être clôturé avant le versement.");
        }
        if (service.getStatut() == StatutService.VERSE) {
            throw new BusinessException("Ce service a déjà été versé.");
        }

        double attendu = totalEncaisse(service.getId())[1];
        double ecart = request.montantRemis() - attendu;
        String commentaire = request.commentaire() != null ? request.commentaire().trim() : null;
        if (ecart != 0 && (commentaire == null || commentaire.isEmpty())) {
            throw new BusinessException("Écart de " + ecart + " FCFA : un commentaire justificatif est obligatoire.");
        }

        Versement versement = versementRepository.save(Versement.builder()
                .service(service)
                .montantAttendu(attendu)
                .montantRemis(request.montantRemis())
                .ecart(ecart)
                .commentaire(commentaire)
                .recuPar(caissier)
                .dateVersement(LocalDateTime.now(clock))
                .build());

        service.setStatut(StatutService.VERSE);
        service.setVersement(versement);
        return toDto(serviceRepository.save(service));
    }

    @Transactional(readOnly = true)
    public List<ServiceReceveurResponseDto> lister(StatutService statut) {
        return serviceRepository.findByStatutOrderByClotureLeAsc(statut).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public ServiceReceveurResponseDto consulter(Long serviceId, Utilisateur auteur) {
        ServiceReceveur service = trouver(serviceId);
        verifierProprietaireOuSupervision(service, auteur);
        return toDto(service);
    }

    private ServiceReceveur trouver(Long serviceId) {
        return serviceRepository.findById(serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("Service introuvable avec l'ID : " + serviceId));
    }

    private void verifierProprietaireOuSupervision(ServiceReceveur service, Utilisateur auteur) {
        boolean supervision = auteur.getRole() == RoleUtilisateur.ROLE_CAISSIER || auteur.getRole() == RoleUtilisateur.ROLE_ADMIN;
        if (!supervision && !Objects.equals(service.getReceveur().getId(), auteur.getId())) {
            throw new AccessDeniedException("Ce service appartient à un autre receveur.");
        }
    }

    /** [nombre, montant] des encaissements valides du service. */
    private double[] totalEncaisse(Long serviceId) {
        Object[] ligne = paiementRepository.totalEncaisseParService(serviceId, StatutBillet.ANNULE).get(0);
        return new double[]{((Number) ligne[0]).doubleValue(), ((Number) ligne[1]).doubleValue()};
    }

    private ServiceReceveurResponseDto toDto(ServiceReceveur s) {
        double[] total = totalEncaisse(s.getId());
        Versement v = s.getVersement();
        Utilisateur r = s.getReceveur();
        return new ServiceReceveurResponseDto(
                s.getId(),
                r.getId(),
                r.getPrenom() + " " + r.getNom(),
                s.getOuvertLe(),
                s.getClotureLe(),
                s.getStatut(),
                (long) total[0],
                total[1],
                v != null ? v.getMontantRemis() : null,
                v != null ? v.getEcart() : null,
                v != null ? v.getCommentaire() : null,
                v != null ? v.getRecuPar().getPrenom() + " " + v.getRecuPar().getNom() : null,
                v != null ? v.getDateVersement() : null
        );
    }
}
