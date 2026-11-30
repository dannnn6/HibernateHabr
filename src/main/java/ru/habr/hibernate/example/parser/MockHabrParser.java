package ru.habr.hibernate.example.parser;

import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCommentDto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class MockHabrParser implements HabrParser {

    private int iteration = 0;

    @Override
    public List<ParsedPublicationDto> parseArticles() {
        iteration++;

        ParsedAuthorDto author = new ParsedAuthorDto(
            "student",
            "Студент",
            new BigDecimal("10.50").add(
                BigDecimal.valueOf(iteration)
            ),
            100
        );

        ParsedCategoryDto java =
            new ParsedCategoryDto("java", "Java");

        ParsedCategoryDto programming =
            new ParsedCategoryDto("programming", "Программирование");

        LocalDateTime publishedAt =
            LocalDateTime.of(2026, 11, 28, 12, 0);

        ParsedCommentDto comment = new ParsedCommentDto(
            "10001",
            "reader",
            publishedAt.plusMinutes(10),
            "Тестовый комментарий. Итерация: " + iteration
        );

        return List.of(
            new ParsedPublicationDto(
                "Первая тестовая статья",
                publishedAt,
                5,
                100 + iteration * 10,
                "Тестовое описание",
                null,
                "https://habr.com/ru/articles/1001/",
                author,
                List.of(java, programming),
                List.of(comment)
            ),

            new ParsedPublicationDto(
                "Вторая тестовая статья",
                publishedAt,
                10,
                200 + iteration * 10,
                "Тестовое описание",
                null,
                "https://habr.com/ru/articles/1002/",
                author,
                List.of(java),
                List.of()
            )
        );
    }
}