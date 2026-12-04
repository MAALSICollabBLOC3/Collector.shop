package com.collector.catalogue.dto;

import java.util.List;

/** Une page de résultats (format stable, indépendant de Spring Data). */
public record PageResponse<T>(
        List<T> contenu,
        int page,
        int taille,
        long totalElements,
        int totalPages
) {
}
