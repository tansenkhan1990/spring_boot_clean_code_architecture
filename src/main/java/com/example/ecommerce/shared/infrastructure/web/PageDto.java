package com.example.ecommerce.shared.infrastructure.web;

import com.example.ecommerce.shared.application.PageResult;

import java.util.List;
import java.util.function.Function;

/** Pagination envelope shared by every paged endpoint. */
public record PageDto<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <S, T> PageDto<T> from(PageResult<S> page, Function<S, T> mapper) {
        return new PageDto<>(page.content().stream().map(mapper).toList(), page.page(), page.size(),
                page.totalElements(), page.totalPages());
    }
}
