package tech.bassoum.malitrans.domain.terrain.api;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tech.bassoum.malitrans.domain.terrain.dto.DonneesEmbarqueesDto;
import tech.bassoum.malitrans.domain.terrain.dto.SyncReponseDto;
import tech.bassoum.malitrans.domain.terrain.dto.SyncValidationsRequestDto;
import tech.bassoum.malitrans.domain.terrain.dto.SyncVentesRequestDto;
import tech.bassoum.malitrans.domain.terrain.service.DonneesEmbarqueesService;
import tech.bassoum.malitrans.domain.terrain.service.SynchronisationService;
import tech.bassoum.malitrans.domain.utilisateur.model.Utilisateur;

import java.time.LocalDate;

/**
 * Terminal POS hors ligne (règle R10) : chargement des données du jour et synchronisation par lots idempotents.
 * Ordre recommandé côté appareil : ventes puis validations.
 */
@RestController
@RequestMapping("/api/sync")
@RequiredArgsConstructor
public class SynchronisationApi {

    private final SynchronisationService synchronisationService;
    private final DonneesEmbarqueesService donneesEmbarqueesService;

    // Ex : GET /api/sync/donnees-embarquees?appareilCode=P01
    @GetMapping("/donnees-embarquees")
    public ResponseEntity<DonneesEmbarqueesDto> donneesEmbarquees(
            @RequestParam String appareilCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(donneesEmbarqueesService.charger(appareilCode, date));
    }

    @PostMapping("/ventes")
    public ResponseEntity<SyncReponseDto> ventes(@Valid @RequestBody SyncVentesRequestDto request,
                                                 @AuthenticationPrincipal Utilisateur receveur) {
        return ResponseEntity.ok(synchronisationService.synchroniserVentes(request, receveur));
    }

    @PostMapping("/validations")
    public ResponseEntity<SyncReponseDto> validations(@Valid @RequestBody SyncValidationsRequestDto request,
                                                      @AuthenticationPrincipal Utilisateur receveur) {
        return ResponseEntity.ok(synchronisationService.synchroniserValidations(request, receveur));
    }
}
