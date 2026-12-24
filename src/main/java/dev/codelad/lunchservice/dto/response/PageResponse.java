package dev.codelad.lunchservice.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * Универсальный ответ с пагинацией.
 *
 * @param <T> тип элемента контента
 */
@Getter
@Builder
public class PageResponse<T> {

    private List<T> content;
    private long totalElements;
    private int totalPages;
    private int number;
    private int size;

    public static <T> PageResponse<T> empty() {
        return PageResponse.<T>builder()
                .content(List.of())
                .totalElements(0)
                .totalPages(0)
                .number(0)
                .size(0)
                .build();
    }
}
