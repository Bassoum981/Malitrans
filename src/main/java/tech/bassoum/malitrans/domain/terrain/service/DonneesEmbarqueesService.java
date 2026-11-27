package tech.bassoum.malitrans.domain.terrain.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.billetterie.enums.StatutTitreTransport;
import tech.bassoum.malitrans.domain.billetterie.model.TitreTransport;
import tech.bassoum.malitrans.domain.billetterie.repository.TitreTransportRepository;
import tech.bassoum.malitrans.domain.billetterie.service.QrCodeService;
import tech.bassoum.malitrans.domain.exploitation.service.HoraireTrajetService;
import tech.bassoum.malitrans.domain.exploitation.service.TrajetService;
import tech.bassoum.malitrans.domain.terrain.dto.DonneesEmbarqueesDto;
import tech.bassoum.malitrans.domain.terrain.dto.DonneesEmbarqueesDto.CleAppareilDto;
import tech.bassoum.malitrans.domain.terrain.model.Appareil;
import tech.bassoum.malitrans.domain.terrain.repository.AppareilRepository;
import tech.bassoum.malitrans.shared.exception.BusinessException;
import tech.bassoum.malitrans.shared.exception.ResourceNotFoundException;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Paquet de données chargé par le POS au début du service, pour fonctionner sans réseau toute la journée. */
@Service
@RequiredArgsConstructor
public class DonneesEmbarqueesService {

    private final Clock clock;
    private final AppareilRepository appareilRepository;
    private final TitreTransportRepository titreRepository;
    private final TrajetService trajetService;
    private final QrCodeService qrCodeService;
    private final HoraireTrajetService horaireTrajetService;
    private final SynchronisationService synchronisationService;

    @Transactional(readOnly = true)
    public DonneesEmbarqueesDto charger(String appareilCode, LocalDate date) {
        Appareil appareil = appareilRepository.findByCode(appareilCode)
                .orElseThrow(() -> new ResourceNotFoundException("Appareil " + appareilCode + " non enrôlé."));
        if (!appareil.getActif()) {
            throw new BusinessException("Appareil " + appareilCode + " révoqué.");
        }
        LocalDate jour = date != null ? date : LocalDate.now(clock);

        return new DonneesEmbarqueesDto(
                LocalDateTime.now(clock),
                jour,
                appareil.getCode(),
                appareil.getDernierCompteur(),
                qrCodeService.clePubliqueServeur(),
                horaireTrajetService.toleranceAvantDepartMinutes(),
                synchronisationService.delaiTransfertMinutes(),
                trajetService.rechercher(null, jour, false),
                appareilRepository.findByActifTrueOrderByCode().stream()
                        .map(a -> new CleAppareilDto(a.getCode(), a.getClePublique()))
                        .toList(),
                titreRepository.findByStatut(StatutTitreTransport.SUSPENDU).stream()
                        .map(TitreTransport::getCodeTitre)
                        .toList()
        );
    }
}
