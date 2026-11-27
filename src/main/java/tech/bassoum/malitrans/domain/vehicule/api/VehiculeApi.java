package tech.bassoum.malitrans.domain.vehicule.api;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tech.bassoum.malitrans.domain.vehicule.model.Vehicule;
import tech.bassoum.malitrans.domain.vehicule.dto.EtatVehiculeRequestDto;
import tech.bassoum.malitrans.domain.vehicule.dto.VehiculeRequestDto;
import tech.bassoum.malitrans.domain.vehicule.service.VehiculeService;
import tech.bassoum.malitrans.shared.exception.ResourceNotFoundException;

import java.util.List;

@RestController
@RequestMapping("/api/admin/vehicules")
@RequiredArgsConstructor
public class VehiculeApi {

    private final VehiculeService vehiculeService;

    @GetMapping
    public ResponseEntity<List<Vehicule>> getAllVehicules() {
        return ResponseEntity.ok(vehiculeService.findAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Vehicule> getVehiculeById(@PathVariable Long id) {
        return vehiculeService.findById(id)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResourceNotFoundException("Véhicule introuvable avec l'ID : " + id));
    }

    @PostMapping
    public ResponseEntity<Vehicule> createVehicule(@Valid @RequestBody Vehicule vehicule) {
        Vehicule saved = vehiculeService.save(vehicule);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Vehicule> updateVehicule(@PathVariable Long id, @Valid @RequestBody VehiculeRequestDto dto) {
        return ResponseEntity.ok(vehiculeService.update(id, dto));
    }

    // Ex : PATCH /api/admin/vehicules/3/etat  {"etat":"EN_SERVICE"}
    @PatchMapping("/{id}/etat")
    public ResponseEntity<Vehicule> changerEtat(@PathVariable Long id, @Valid @RequestBody EtatVehiculeRequestDto dto) {
        return ResponseEntity.ok(vehiculeService.changerEtat(id, dto.etat()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteVehicule(@PathVariable Long id) {
        if (vehiculeService.findById(id).isEmpty()) {
            throw new ResourceNotFoundException("Véhicule introuvable avec l'ID : " + id);
        }
        vehiculeService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
