package ru.habr.hibernate.example.parser;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCommentDto;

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
}