package ru.habr.hibernate.example.parser;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCommentDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.anyString;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JsoupHabrParserTest {

    private final JsoupHabrParser parser =
        new JsoupHabrParser(1);

    private Document loadHtml(String filename)
        throws IOException {

        try (InputStream stream = getClass()
            .getResourceAsStream("/html/" + filename)) {

            assertNotNull(stream);

            return Jsoup.parse(
                stream, "UTF-8", "https://habr.com"
            );
        }
    }

    @Test
    void parsesRootComments() throws IOException {
        // Arrange
        Document document = loadHtml("comments.html");

        // Act
        List<ParsedCommentDto> comments =
            parser.parseComments(document, "1113624");

        // Assert
        assertEquals(21, comments.size());

        ParsedCommentDto first = comments.getFirst();

        assertEquals("30687090", first.externalId());
        assertEquals("CitizenOfDreams", first.author());

        assertEquals(
            LocalDateTime.of(2026, 11, 28, 20, 13, 25),
            first.publishedAt()
        );

        assertFalse(first.text().isBlank());

        // Вложенный комментарий не должен попасть в список
        assertFalse(comments.stream().anyMatch(
            comment -> comment.externalId().equals("30687230")
        ));
    }

    @Test
    void parsesEmptyComments() throws IOException {
        // Arrange
        Document document = loadHtml("comments-empty.html");

        // Act
        List<ParsedCommentDto> comments =
            parser.parseComments(document, "1113656");

        // Assert
        assertTrue(comments.isEmpty());
    }

    @Test
    void parsesPublicationAndAuthor() throws IOException {
        // Arrange
        Document articles = loadHtml("articles-page1.html");
        Document profile = loadHtml("author.html");

        articles.select(
            "article.tm-articles-list__item:not([id='1112766'])"
        ).remove();

        JsoupHabrParser testParser = spy(new JsoupHabrParser(1));

        doAnswer(invocation -> {
            String url = invocation.getArgument(0);

            return switch (url) {
                case "https://habr.com/ru/articles/" -> articles;
                case "https://habr.com/ru/users/EgorKotkin/" -> profile;
                default -> throw new AssertionError(
                    "Неожиданный HTTP-запрос: " + url
                );
            };
        }).when(testParser).loadDocument(anyString());

        // Act
        List<ParsedPublicationDto> result = testParser.parseArticles();

        // Assert
        assertEquals(1, result.size());

        ParsedPublicationDto article = result.getFirst();

        assertEquals(
            "https://habr.com/ru/articles/1112766/",
            article.fullTextUrl()
        );

        assertEquals(12, article.viewsCount());
        assertEquals(4, article.readingTime());

        assertEquals(
            LocalDateTime.of(2026, 11, 29, 9, 54, 59),
            article.publishedAt()
        );

        assertFalse(article.previewText().isBlank());
        assertNotNull(article.imageUrl());

        assertEquals("EgorKotkin", article.author().nickname());
        assertEquals("Егорро", article.author().name());
        assertEquals(new BigDecimal("61.8"), article.author().rating());
        assertEquals(411, article.author().followersCount());

        assertEquals(1, article.categories().size());
        assertEquals(
            "i_am_advertising",
            article.categories().getFirst().slug()
        );

        assertTrue(article.comments().isEmpty());

        verify(testParser).loadDocument(
            "https://habr.com/ru/users/EgorKotkin/"
        );
    }

    @Test
    void parsesPublicationWithoutImage() throws IOException {
        // Arrange
        Document document = loadHtml("articles-page2.html");

        document.select(
            "article.tm-articles-list__item:not([id='1112588'])"
        ).remove();

        Map<String, ParsedAuthorDto> authors = new HashMap<>();

        authors.put(
            "emil_easy",
            new ParsedAuthorDto(
                "emil_easy",
                "Эмиль Мухаметзянов",
                null,
                null
            )
        );

        JsoupHabrParser testParser = spy(new JsoupHabrParser(1));

        doThrow(new AssertionError("HTTP-запрос запрещён"))
            .when(testParser).loadDocument(anyString());

        // Act
        List<ParsedPublicationDto> result =
            testParser.parsePage(document, authors);

        // Assert
        assertEquals(1, result.size());

        ParsedPublicationDto article = result.getFirst();

        assertEquals(44, article.viewsCount());
        assertEquals(7, article.readingTime());
        assertEquals(3, article.categories().size());

        assertNull(article.imageUrl());
        assertTrue(article.comments().isEmpty());

        verify(testParser, never()).loadDocument(anyString());
    }

    @Test
    void incorrectPages() {
        // Arrange
        int pages = 0;

        // Act
        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> new JsoupHabrParser(pages)
        );

        // Assert
        assertEquals(
            "Количество страниц должно быть положительным",
            exception.getMessage()
        );
    }
}