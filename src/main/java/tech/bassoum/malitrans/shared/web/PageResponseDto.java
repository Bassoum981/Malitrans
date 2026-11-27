package tech.bassoum.malitrans.shared.web;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * Format de page stable exposé aux clients (indépendant de la sérialisation interne de Spring Data).
 */
public record PageResponseDto<T>(List<T> contenu, int page, int taille, long totalElements, int totalPages) {

    public static <E, T> PageResponseDto<T> de(Page<E> page, Function<E, T> mapper) {
        return new PageResponseDto<>(page.getContent().stream().map(mapper).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
