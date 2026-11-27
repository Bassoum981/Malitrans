package tech.bassoum.malitrans.domain.terrain.dto;

import tech.bassoum.malitrans.domain.terrain.enums.TypeAnomalie;

import java.time.LocalDateTime;

public record AnomalieResponseDto(Long id, TypeAnomalie type, String description, LocalDateTime detecteeLe,
                                  Long agentId, String agentNomComplet, String appareilCode, Long affectationId,
                                  String numeroBillet, boolean resolue) {}
