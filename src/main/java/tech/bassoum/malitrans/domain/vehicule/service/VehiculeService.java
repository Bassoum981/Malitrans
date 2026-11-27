package tech.bassoum.malitrans.domain.vehicule.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.bassoum.malitrans.domain.vehicule.dto.VehiculeRequestDto;
import tech.bassoum.malitrans.domain.vehicule.enums.StatutVehicule;
import tech.bassoum.malitrans.domain.vehicule.model.Vehicule;
import tech.bassoum.malitrans.domain.vehicule.repository.VehiculeRepository;
import tech.bassoum.malitrans.shared.exception.BusinessException;
import tech.bassoum.malitrans.shared.exception.ResourceNotFoundException;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class VehiculeService {

    private final VehiculeRepository vehiculeRepository;

    public List<Vehicule> findAll() {
        return vehiculeRepository.findAll();
    }

    public Optional<Vehicule> findById(Long id) {
        return vehiculeRepository.findById(id);
    }

    @Transactional
    public Vehicule save(Vehicule vehicule) {
        return vehiculeRepository.save(vehicule);
    }

    @Transactional
    public Vehicule update(Long id, VehiculeRequestDto dto) {
        Vehicule vehicule = trouver(id);
        boolean immatriculationPrise = vehiculeRepository.findByImmatriculation(dto.immatriculation().trim())
                .filter(v -> !Objects.equals(v.getId(), id))
                .isPresent();
        if (immatriculationPrise) {
            throw new BusinessException("L'immatriculation " + dto.immatriculation() + " est déjà utilisée.");
        }
        vehicule.setNumeroBus(dto.numeroBus());
        vehicule.setImmatriculation(dto.immatriculation().trim());
        vehicule.setMarque(dto.marque());
        vehicule.setModele(dto.modele());
        vehicule.setAnnee(dto.annee());
        vehicule.setCapaciteAssise(dto.capaciteAssise());
        vehicule.setCapaciteDebout(dto.capaciteDebout());
        vehicule.setKilometrage(dto.kilometrage());
        vehicule.setCarburant(dto.carburant());
        vehicule.setEtat(dto.etat());
        vehicule.setGpsActif(dto.gpsActif());
        return vehiculeRepository.save(vehicule);
    }

    /** Changement d'état (remise en service après réparation, passage en maintenance…). */
    @Transactional
    public Vehicule changerEtat(Long id, StatutVehicule etat) {
        Vehicule vehicule = trouver(id);
        vehicule.setEtat(etat);
        return vehiculeRepository.save(vehicule);
    }

    @Transactional
    public void delete(Long id) {
        vehiculeRepository.deleteById(id);
    }

    private Vehicule trouver(Long id) {
        return vehiculeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Véhicule introuvable avec l'ID : " + id));
    }
}
