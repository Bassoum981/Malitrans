package tech.bassoum.malitrans.domain.rapport.api;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tech.bassoum.malitrans.domain.rapport.dto.EcartCaisseDto;
import tech.bassoum.malitrans.domain.rapport.dto.RapportRecettesDto;
import tech.bassoum.malitrans.domain.rapport.service.RapportService;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/rapports")
@RequiredArgsConstructor
public class RapportApi {

    private final RapportService rapportService;
    private final Clock clock;

    // Ex : GET /api/rapports/recettes?date=2026-11-27 (aujourd'hui par défaut)
    @GetMapping("/recettes")
    public ResponseEntity<RapportRecettesDto> recettes(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(rapportService.recettesDuJour(date != null ? date : LocalDate.now(clock)));
    }

    // Ex : GET /api/rapports/ecarts?du=2026-11-01&au=2026-11-30
    @GetMapping("/ecarts")
    public ResponseEntity<List<EcartCaisseDto>> ecarts(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return ResponseEntity.ok(rapportService.ecarts(du, au));
    }
}
