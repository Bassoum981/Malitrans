package tech.bassoum.malitrans.domain.terrain.api;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import tech.bassoum.malitrans.domain.terrain.dto.AnomalieResponseDto;
import tech.bassoum.malitrans.domain.terrain.repository.AnomalieRepository;
import tech.bassoum.malitrans.shared.exception.BusinessException;

import java.time.LocalDate;
import java.util.List;

/** Audit des anomalies détectées à la synchronisation (admin). */
@RestController
@RequestMapping("/api/rapports/anomalies")
@RequiredArgsConstructor
public class AnomalieApi {

    private final AnomalieRepository anomalieRepository;

    // Ex : GET /api/rapports/anomalies?du=2026-11-01&au=2026-11-30&inclureResolues=false
    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<List<AnomalieResponseDto>> lister(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
            @RequestParam(defaultValue = "false") boolean inclureResolues) {
        if (au.isBefore(du)) {
            throw new BusinessException("La date de fin doit être postérieure ou égale à la date de début.");
        }
        return ResponseEntity.ok(anomalieRepository.entre(du.atStartOfDay(), au.plusDays(1).atStartOfDay(), inclureResolues)
                .stream()
                .map(a -> new AnomalieResponseDto(a.getId(), a.getType(), a.getDescription(), a.getDetecteeLe(),
                        a.getAgent().getId(), a.getAgent().getPrenom() + " " + a.getAgent().getNom(), a.getAppareilCode(),
                        a.getAffectation() != null ? a.getAffectation().getId() : null,
                        a.getBillet() != null ? a.getBillet().getNumeroBillet() : null,
                        a.getResolue()))
                .toList());
    }
}
