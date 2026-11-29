package ru.habr.hibernate.example.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record ParsedPublicationDto(
    String title,
    LocalDateTime publishedAt,
    Integer readingTime,
    Integer viewsCount,
    String previewText,
    String imageUrl,
    String fullTextUrl,
    ParsedAuthorDto author,
    List<ParsedCategoryDto> categories,
    List<ParsedCommentDto> comments
) {

    public record ParsedAuthorDto(
        String nickname,
        String name,
        BigDecimal rating,
        Integer followersCount
    ) {}

    public record ParsedCategoryDto(
        String slug,
        String title
    ) {}

    public record ParsedCommentDto(
        String externalId,
        String author,
        LocalDateTime publishedAt,
        String text
    ) {}
}