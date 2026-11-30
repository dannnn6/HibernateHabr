package ru.habr.hibernate.example.parser;

import org.jsoup.Jsoup;
import org.jsoup.Connection;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.io.UncheckedIOException;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;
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

    private Document withState(String state, String html) {
        return Jsoup.parse("<script>window.unrelated=1;</script>"
            + "<script>window.__PINIA_STATE__=" + state + ";window.after=1;</script>"
            + html, "https://habr.com");
    }

    private Document articlePage(String id, String statistics, String html) {
        return withState("""
            {"articlesList":{"articlesList":{"%s":{"statistics":%s}}}}
            """.formatted(id, statistics), html);
    }

    private String articleFields(String href) {
        return """
            <a class="tm-title__link" href="%s">Title</a>
            <a class="tm-user-info__username">@reader</a>
            <time datetime="2026-11-29T12:00:00+03:00"></time>
            """.formatted(href);
    }

    private String articleCard(String id, String fields) {
        return """
            <article class="tm-articles-list__item" id="%s">%s</article>
            """.formatted(id, fields);
    }

    private Map<String, ParsedAuthorDto> cachedAuthor() {
        return new HashMap<>(Map.of("reader",
            new ParsedAuthorDto("reader", "Reader", BigDecimal.ONE, 5)));
    }

    private Document authorPage(String name, String rating, String followers) {
        return withState("""
            {"users":{"authorRefs":{"reader":{"fullname":%s,
              "rating":%s,"followStats":{"followersCount":%s}}}}}
            """.formatted(name, rating, followers), "");
    }

    @Test
    void parsesAlternativeCardAndOptionalFields() throws IOException {
        // Arrange
        Document document = articlePage("1", "{\"readingCount\":15,\"commentsCount\":0}", """
            <div class="tm-articles-list"><div class="tm-article-snippet" id="1">
            %s
            <div class="lead"><img data-src="/image.png"></div>
            <a class="tm-publication-hub__link" href="/ru/hubs/java/">Java*</a>
            <a class="tm-publication-hub__link" href="/ru/hubs/java/">Java</a>
            <a class="tm-publication-hub__link" href="/ru/hubs/">Invalid slug</a>
            <a class="tm-publication-hub__link" href="/ru/hubs/testing/">*</a>
            </div></div>
            """.formatted(articleFields("/ru/articles/1?test=1#fragment")));

        // Act
        ParsedPublicationDto article = parser.parsePage(document, cachedAuthor()).getFirst();

        // Assert
        assertEquals("https://habr.com/ru/articles/1/", article.fullTextUrl());
        assertEquals(LocalDateTime.of(2026, 11, 29, 9, 0), article.publishedAt());
        assertNull(article.readingTime());
        assertEquals("", article.previewText());
        assertEquals("https://habr.com/image.png", article.imageUrl());
        assertEquals(List.of(new ParsedCategoryDto("java", "Java")), article.categories());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "src=\"data:image/png;base64,AAAA\""})
    void ignoresUnusableImageUrls(String imageAttributes) throws IOException {
        // Arrange
        String fields = articleFields("/ru/articles/1/") + """
            <div class="tm-article-snippet__lead">Preview<img %s></div>
            """.formatted(imageAttributes);
        Document document = articlePage("1", "{\"readingCount\":10,\"commentsCount\":0}",
            articleCard("1", fields));

        // Act
        ParsedPublicationDto article = parser.parsePage(document, cachedAuthor()).getFirst();

        // Assert
        assertEquals("Preview", article.previewText());
        assertNull(article.imageUrl());
        assertTrue(article.categories().isEmpty());
    }

    @Test
    void rejectsPageWithoutArticleCards() {
        // Arrange
        Document document = withState("{}", "<p>Empty page</p>");

        // Act / Assert
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> parser.parsePage(document, cachedAuthor()));
        assertEquals("Не найдены карточки публикаций", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "1.25", "2147483648"})
    void rejectsInvalidViewCounts(String count) {
        // Arrange
        Document document = articlePage("1", "{\"readingCount\":" + count + "}",
            articleCard("1", articleFields("/ru/articles/1/")));

        // Act / Assert
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> parser.parsePage(document, cachedAuthor()));
        assertEquals("Не удалось разобрать ни одной публикации", exception.getMessage());
    }

    @Test
    void rejectsCardsWithoutRequiredTitleOrUrl() {
        // Arrange
        Document document = withState("{}", articleCard("1", "<p>No title</p>")
            + articleCard("2", "<a class=\"tm-title__link\">No URL</a>"));

        // Act / Assert
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> parser.parsePage(document, cachedAuthor()));
        assertEquals("Не удалось разобрать ни одной публикации", exception.getMessage());
    }

    @Test
    void preservesValidArticlesAfterNetworkFailureForOneAuthor() throws IOException {
        // Arrange
        String invalid = articleCard("2", articleFields("/ru/articles/2/")
            .replace("@reader", "@unavailable"));
        Document document = withState("""
            {"articlesList":{"articlesList":{
              "1":{"statistics":{"readingCount":10,"commentsCount":0}},
              "2":{"statistics":{"readingCount":20,"commentsCount":0}}
            }}}
            """, invalid + articleCard("1", articleFields("/ru/articles/1/")));
        JsoupHabrParser testParser = spy(new JsoupHabrParser(1));
        doAnswer(invocation -> {
            String url = invocation.getArgument(0);
            if (url.equals("https://habr.com/ru/users/unavailable/")) {
                throw new IOException("Profile unavailable");
            }
            throw new AssertionError("Unexpected request: " + url);
        }).when(testParser).loadDocument(anyString());

        // Act
        List<ParsedPublicationDto> articles = testParser.parsePage(document, cachedAuthor());

        // Assert
        assertEquals(1, articles.size());
        assertEquals("https://habr.com/ru/articles/1/", articles.getFirst().fullTextUrl());
    }

    @Test
    void wrapsListPageNetworkError() throws IOException {
        // Arrange
        JsoupHabrParser testParser = spy(new JsoupHabrParser(1));
        IOException failure = new IOException("Network unavailable");
        doThrow(failure).when(testParser).loadDocument(anyString());

        // Act / Assert
        UncheckedIOException exception = assertThrows(UncheckedIOException.class,
            testParser::parseArticles);
        assertSame(failure, exception.getCause());
    }

    @Test
    void loadsTwoPagesReusesAuthorAndFetchesComments() throws IOException {
        // Arrange: unknown comment count must also trigger a request
        Document page1 = articlePage("1", "{\"readingCount\":10}",
            articleCard("1", articleFields("/ru/articles/1/")));
        Document page2 = articlePage("2", "{\"readingCount\":20,\"commentsCount\":3}",
            articleCard("2", articleFields("/ru/articles/2/")));
        Document profile = authorPage("\"Reader\"", "1.5", "5");
        Document comments = withState("""
            {"comments":{"articleComments":{
              "1":{"root":[],"refs":{}},
              "2":{"root":["1","2","3"],"refs":{
                "1":{"status":"published","isPostAuthor":false,
                    "author":{"alias":"visitor"},"timePublished":"2026-11-29T12:30:00+03:00",
                    "message":"<b>Comment</b>"},
                "2":{"status":"published","isPostAuthor":true},
                "3":{"status":"deleted","isPostAuthor":false}
              }}
            }}}
            """, "");
        JsoupHabrParser testParser = spy(new JsoupHabrParser(2));
        doAnswer(invocation -> {
            String url = invocation.getArgument(0);
            return switch (url) {
                case "https://habr.com/ru/articles/" -> page1;
                case "https://habr.com/ru/articles/page2/" -> page2;
                case "https://habr.com/ru/users/reader/" -> profile;
                case "https://habr.com/ru/articles/1/comments/",
                     "https://habr.com/ru/articles/2/comments/" -> comments;
                default -> throw new AssertionError("Unexpected request: " + url);
            };
        }).when(testParser).loadDocument(anyString());

        // Act
        List<ParsedPublicationDto> articles = testParser.parseArticles();

        // Assert
        assertEquals(2, articles.size());
        assertSame(articles.getFirst().author(), articles.getLast().author());
        assertTrue(articles.getFirst().comments().isEmpty());
        assertEquals(List.of(new ParsedCommentDto("1", "visitor",
            LocalDateTime.of(2026, 11, 29, 9, 30), "Comment")),
            articles.getLast().comments());
        verify(testParser, times(1)).loadDocument("https://habr.com/ru/users/reader/");
        verify(testParser).loadDocument("https://habr.com/ru/articles/page2/");
        verify(testParser).loadDocument("https://habr.com/ru/articles/1/comments/");
        verify(testParser).loadDocument("https://habr.com/ru/articles/2/comments/");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"   \""})
    void usesNicknameWhenAuthorNameIsMissing(String name) {
        // Arrange
        Document profile = authorPage(name, "106.5", "70");

        // Act
        ParsedAuthorDto author = parser.parseAuthor(profile, "Reader");

        // Assert
        assertEquals("Reader", author.name());
        assertEquals("Reader", author.nickname());
        assertEquals(new BigDecimal("106.5"), author.rating());
        assertEquals(70, author.followersCount());
    }

    @Test
    void rejectsUnknownAuthor() {
        // Arrange
        Document profile = authorPage("null", "1.5", "5");

        // Act / Assert
        assertThrows(IllegalStateException.class, () -> parser.parseAuthor(profile, "other"));
    }

    @Test
    void rejectsInvalidAuthorStatistics() {
        // Arrange
        Document invalidRating = authorPage("null", "null", "5");
        Document invalidFollowers = authorPage("null", "1.5", "null");

        // Act / Assert
        assertThrows(IllegalStateException.class, () -> parser.parseAuthor(invalidRating, "reader"));
        assertThrows(IllegalStateException.class, () -> parser.parseAuthor(invalidFollowers, "reader"));
    }

    @Test
    void rejectsMissingOrMalformedPiniaState() {
        // Arrange
        Document missing = Jsoup.parse("<script>window.other=1;</script>");
        Document malformed = withState("{ invalid json", "");

        // Act / Assert
        assertThrows(IllegalStateException.class, () -> parser.parseAuthor(missing, "reader"));
        assertThrows(UncheckedIOException.class, () -> parser.parseAuthor(malformed, "reader"));
    }

    @Test
    void rejectsMissingCommentData() {
        // Arrange
        Document missingRoot = withState("""
            {"comments":{"articleComments":{"1":{"refs":{}}}}}
            """, "");
        Document missingRefs = withState("""
            {"comments":{"articleComments":{"1":{"root":[]}}}}
            """, "");
        Document missingComment = withState("""
            {"comments":{"articleComments":{"1":{"root":["42"],"refs":{}}}}}
            """, "");

        // Act / Assert
        assertThrows(IllegalStateException.class, () -> parser.parseComments(missingRoot, "1"));
        assertThrows(IllegalStateException.class, () -> parser.parseComments(missingRefs, "1"));
        assertThrows(IllegalStateException.class, () -> parser.parseComments(missingComment, "1"));
    }

    @Test
    void loadsDocumentWithConfiguredHttpOptions() throws IOException {
        // Arrange
        String url = "https://habr.com/ru/articles/";
        Document document = Jsoup.parse("<p>Response</p>");
        Connection connection = mock(Connection.class, RETURNS_SELF);
        when(connection.get()).thenReturn(document);

        try (var jsoup = mockStatic(Jsoup.class)) {
            jsoup.when(() -> Jsoup.connect(url)).thenReturn(connection);

            // Act
            Document result = parser.loadDocument(url);

            // Assert
            assertSame(document, result);
            verify(connection).userAgent("Mozilla/5.0 (compatible; HibernateHabr/1.0)");
            verify(connection).timeout(15000);
            verify(connection).maxBodySize(0);
            verify(connection).get();
        }
    }
}