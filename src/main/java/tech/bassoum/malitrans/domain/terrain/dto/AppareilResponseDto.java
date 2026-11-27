package tech.bassoum.malitrans.domain.terrain.dto;

import java.time.LocalDateTime;

public record AppareilResponseDto(Long id, String code, String libelle, String clePublique, boolean actif,
                                  LocalDateTime enroleLe, LocalDateTime revoqueLe, long dernierCompteur) {}
