package ru.habr.hibernate.example.parser;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCommentDto;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Locale;

public class JsoupHabrParser implements HabrParser {

    private static final Logger logger =
        LogManager.getLogger(JsoupHabrParser.class);
    private static final ObjectMapper objectMapper =
        new ObjectMapper();
    private static final String BASE_URL = "https://habr.com";
    private static final String ARTICLES_URL = BASE_URL + "/ru/articles/";

    private final int pages;

    public JsoupHabrParser(int pages) {
        if (pages < 1) {
            throw new IllegalArgumentException(
                "Количество страниц должно быть положительным"
            );
        }

        this.pages = pages;
    }

    @Override
    public List<ParsedPublicationDto> parseArticles() {
        List<ParsedPublicationDto> result = new ArrayList<>();

        Map<String, ParsedAuthorDto> authors = new HashMap<>();

        try {
            for (int page = 1; page <= pages; page++) {
                String url = ARTICLES_URL;

                if (page > 1) {
                    url += "page" + page + "/";
                }

                Document document = loadDocument(url);

                result.addAll(parsePage(document, authors));
            }

        } catch (IOException e) {
            throw new UncheckedIOException(
                "Ошибка загрузки Habr", e
            );
        }

        logger.info("Получено публикаций: {}", result.size());

        return result;
    }

    Document loadDocument(String url) throws IOException {
        logger.info("Загрузка страницы: {}", url);

        return Jsoup.connect(url)
            .userAgent("Mozilla/5.0 (compatible; HibernateHabr/1.0)")
            .timeout(15000)
            .maxBodySize(0)
            .get();
    }

    List<ParsedPublicationDto> parsePage(
        Document document,
        Map<String, ParsedAuthorDto> authors)
        throws IOException {

        List<ParsedPublicationDto> result = new ArrayList<>();

        JsonNode articlesData = getPiniaState(document)
            .path("articlesList")
            .path("articlesList");

        Elements articles = document.select(
            "article.tm-articles-list__item:not(.tm-voice-article)"
        );

        if (articles.isEmpty()) {
            articles = document.select(
                ".tm-articles-list .tm-article-snippet"
            );
        }

        if (articles.isEmpty()) {
            throw new IllegalStateException(
                "Не найдены карточки публикаций"
            );
        }

        for (Element article : articles) {
            try {
                result.add(
                    parseArticle(article, authors, articlesData)
                );

            } catch (RuntimeException e) {
                logger.warn(
                    "Ошибка разбора публикации: {}",
                    article.id(), e
                );
            }
        }

        if (result.isEmpty()) {
            throw new IllegalStateException(
                "Не удалось разобрать ни одной публикации"
            );
        }

        return result;
    }

    private ParsedPublicationDto parseArticle(
        Element article,
        Map<String, ParsedAuthorDto> authors,
        JsonNode articlesData)
        throws IOException {

        Element titleElement = required(
            article, "a.tm-title__link"
        );

        String title = titleElement.text();

        String url = titleElement.absUrl("href")
            .split("[?#]", 2)[0];

        if (url.isBlank()) {
            throw new IllegalStateException(
                "Не найден URL публикации"
            );
        }

        if (!url.endsWith("/")) {
            url += "/";
        }

        String nickname = required(
            article, ".tm-user-info__username"
        ).text().replaceFirst("^@", "");

        String dateText = required(
            article, "time[datetime]"
        ).attr("datetime");

        LocalDateTime publishedAt = OffsetDateTime.parse(dateText)
            .withOffsetSameInstant(ZoneOffset.UTC)
            .toLocalDateTime();

        Element readingElement = article.selectFirst(
            ".tm-article-reading-time__label"
        );

        Integer readingTime = readingElement == null
            ? null
            : Integer.parseInt(
            readingElement.text().replaceAll("\\D", "")
        );

        JsonNode views = articlesData
            .path(article.id())
            .path("statistics")
            .path("readingCount");

        if (!views.isIntegralNumber() || !views.canConvertToInt()) {
            throw new IllegalStateException(
                "Не найдены просмотры статьи: " + article.id()
            );
        }

        Integer viewsCount = views.intValue();

        Element preview = article.selectFirst(
            ".article-formatted-body"
        );

        if (preview == null) {
            preview = article.selectFirst(
                ".tm-article-snippet__lead"
            );
        }

        String previewText = preview == null
            ? ""
            : preview.text();

        String imageUrl = parseImage(article, preview);

        List<ParsedCategoryDto> categories =
            parseCategories(article);

        ParsedAuthorDto author = authors.get(nickname);

        if (author == null) {
            Document profile = loadDocument(
                BASE_URL + "/ru/users/" + nickname + "/"
            );

            author = parseAuthor(profile, nickname);

            authors.put(nickname, author);
        }

        List<ParsedCommentDto> comments = List.of();

        JsonNode commentsCount = articlesData
            .path(article.id())
            .path("statistics")
            .path("commentsCount");

        if (!commentsCount.isIntegralNumber()
            || commentsCount.intValue() > 0) {

            Document commentsPage = loadDocument(
                url + "comments/"
            );

            comments = parseComments(
                commentsPage, article.id()
            );
        }

        return new ParsedPublicationDto(
            title,
            publishedAt,
            readingTime,
            viewsCount,
            previewText,
            imageUrl,
            url,
            author,
            categories,
            comments
        );
    }

    List<ParsedCategoryDto> parseCategories(Element article) {
        List<ParsedCategoryDto> categories = new ArrayList<>();

        Element container = article.selectFirst(
            ".tm-article-snippet__hubs-container, " +
                ".tm-publication-hubs__container"
        );

        Elements hubs;

        if (container != null) {
            hubs = container.select("a[href*='/hubs/']");
        } else {
            hubs = article.select(
                "a.tm-publication-hub__link[href*='/hubs/'], " +
                    ".tm-article-snippet__hubs a[href*='/hubs/']"
            );
        }

        for (Element hub : hubs) {
            String url = hub.attr("href");

            String slug = url.substring(
                url.indexOf("/hubs/") + 6
            ).split("[/?#]", 2)[0];

            String title = hub.text()
                .replace("*", "")
                .trim();

            if (!slug.isBlank() && !title.isBlank()) {
                ParsedCategoryDto category =
                    new ParsedCategoryDto(slug, title);

                if (!categories.contains(category)) {
                    categories.add(category);
                }
            }
        }

        return categories;
    }

    private String parseImage(Element article, Element preview) {
        Element image = preview == null
            ? null
            : preview.selectFirst("img");

        if (image == null) {
            image = article.selectFirst(
                ".lead img, .tm-article-body img"
            );
        }

        if (image == null) {
            return null;
        }

        String url = image.absUrl("data-src");

        if (url.isBlank()) {
            url = image.absUrl("src");
        }

        if (url.isBlank() || url.startsWith("data:")) {
            return null;
        }

        return url;
    }

    ParsedAuthorDto parseAuthor(
        Document document, String nickname) {

        JsonNode author = getPiniaState(document)
            .path("users")
            .path("authorRefs")
            .path(nickname.toLowerCase(Locale.ROOT));

        if (!author.isObject()) {
            throw new IllegalStateException(
                "Не найдены данные автора: " + nickname
            );
        }

        String name = author.path("fullname").asText(nickname);

        if (name.isBlank()) {
            name = nickname;
        }

        JsonNode ratingNode = author.path("rating");
        JsonNode followersNode = author.path("followStats")
            .path("followersCount");

        if (!ratingNode.isNumber() || !followersNode.isIntegralNumber()) {
            throw new IllegalStateException(
                "Не найдена статистика автора: " + nickname
            );
        }

        BigDecimal rating = ratingNode.decimalValue();
        Integer followers = followersNode.intValue();

        return new ParsedAuthorDto(
            nickname,
            name,
            rating,
            followers
        );
    }

    private Element required(Element parent, String selector) {
        Element element = parent.selectFirst(selector);

        if (element == null) {
            throw new IllegalStateException(
                "Не найден элемент: " + selector
            );
        }

        return element;
    }

    private JsonNode getPiniaState(Document document) {
        String prefix = "window.__PINIA_STATE__=";

        for (Element script : document.select("script")) {
            String data = script.data().trim();

            if (data.startsWith(prefix)) {
                String json = data.substring(prefix.length());

                try (JsonParser parser =
                         objectMapper.getFactory().createParser(json)) {

                    return objectMapper.readTree(parser);

                } catch (IOException e) {
                    throw new UncheckedIOException(
                        "Ошибка разбора JSON Habr", e
                    );
                }
            }
        }

        throw new IllegalStateException(
            "В HTML не найдены данные Habr"
        );
    }

    List<ParsedCommentDto> parseComments(
        Document document, String articleId) {

        List<ParsedCommentDto> result = new ArrayList<>();

        JsonNode comments = getPiniaState(document)
            .path("comments")
            .path("articleComments")
            .path(articleId);

        JsonNode root = comments.path("root");
        JsonNode refs = comments.path("refs");

        if (!root.isArray() || !refs.isObject()) {
            throw new IllegalStateException(
                "Не найдены комментарии статьи: " + articleId
            );
        }

        for (JsonNode rootId : root) {
            String id = rootId.asText();

            JsonNode comment = refs.path(id);

            if (!comment.isObject()) {
                throw new IllegalStateException(
                    "Не найден комментарий: " + id
                );
            }

            if (comment.path("status").asText().equals("published")
                && !comment.path("isPostAuthor").asBoolean()) {

                String author = comment.path("author")
                    .path("alias")
                    .asText();

                LocalDateTime publishedAt = OffsetDateTime.parse(
                        comment.path("timePublished").asText()
                    )
                    .withOffsetSameInstant(ZoneOffset.UTC)
                    .toLocalDateTime();

                String text = Jsoup.parse(
                    comment.path("message").asText()
                ).text();

                result.add(new ParsedCommentDto(
                    id,
                    author,
                    publishedAt,
                    text
                ));
            }
        }

        return result;
    }
}