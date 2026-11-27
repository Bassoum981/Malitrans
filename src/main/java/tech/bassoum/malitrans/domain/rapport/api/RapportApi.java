package tech.bassoum.malitrans.domain.rapport.api;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tech.bassoum.malitrans.domain.rapport.dto.EcartCaisseDto;
import tech.bassoum.malitrans.domain.rapport.dto.RapportRecettesDto;
import tech.bassoum.malitrans.domain.rapport.service.RapportService;
import tech.bassoum.malitrans.domain.rapport.service.TableauDeBordService;
import tech.bassoum.malitrans.domain.rapport.service.ExportCsvService;
import tech.bassoum.malitrans.domain.rapport.dto.TableauDeBordDto;
import tech.bassoum.malitrans.shared.exception.ResourceNotFoundException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/rapports")
@RequiredArgsConstructor
public class RapportApi {

    private final RapportService rapportService;
    private final TableauDeBordService tableauDeBordService;
    private final ExportCsvService exportCsvService;
    private final Clock clock;

    // Ex : GET /api/rapports/recettes?date=2026-11-27 (aujourd'hui par défaut)
    @GetMapping("/recettes")
    public ResponseEntity<RapportRecettesDto> recettes(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(rapportService.recettesDuJour(date != null ? date : LocalDate.now(clock)));
    }

    // Ex : GET /api/rapports/tableau-de-bord?date=2026-11-27 (aujourd'hui par défaut)
    @GetMapping("/tableau-de-bord")
    public ResponseEntity<TableauDeBordDto> tableauDeBord(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(tableauDeBordService.calculer(date != null ? date : LocalDate.now(clock)));
    }

    // Ex : GET /api/rapports/exports/ventes.csv?du=2026-11-01&au=2026-11-30 (idem versements.csv, validations.csv)
    @GetMapping("/exports/{type}.csv")
    public ResponseEntity<byte[]> exporter(@PathVariable String type,
                                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
                                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        byte[] contenu = switch (type) {
            case "ventes" -> exportCsvService.ventes(du, au);
            case "versements" -> exportCsvService.versements(du, au);
            case "validations" -> exportCsvService.validations(du, au);
            default -> throw new ResourceNotFoundException("Export inconnu : " + type + " (ventes, versements, validations).");
        };
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("malitrans-" + type + "-" + du + "-" + au + ".csv").build().toString())
                .body(contenu);
    }

    // Ex : GET /api/rapports/ecarts?du=2026-11-01&au=2026-11-30
    @GetMapping("/ecarts")
    public ResponseEntity<List<EcartCaisseDto>> ecarts(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au) {
        return ResponseEntity.ok(rapportService.ecarts(du, au));
    }
}
