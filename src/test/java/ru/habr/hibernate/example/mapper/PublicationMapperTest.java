package ru.habr.hibernate.example.mapper;

import org.junit.jupiter.api.Test;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.entity.Category;
import ru.habr.hibernate.example.entity.Publication;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCommentDto;
import ru.habr.hibernate.example.entity.Comment;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PublicationMapperTest {

    private final PublicationMapper mapper = new PublicationMapper();

    private ParsedPublicationDto createDto(int views) {
        return createDto(views, List.of());
    }

    private ParsedPublicationDto createDto(
        int views,
        List<ParsedCommentDto> comments) {

        return new ParsedPublicationDto(
            "Тестовая статья",
            LocalDateTime.of(2026, 11, 28, 12, 0),
            10,
            views,
            "Описание статьи",
            null,
            "https://habr.com/ru/articles/123/",
            new ParsedAuthorDto(
                "author",
                "Автор",
                new BigDecimal("12.50"),
                100
            ),
            List.of(),
            comments
        );
    }

    @Test
    void createsPublicationWithRelations() {
        // Arrange
        ParsedPublicationDto dto = createDto(100);
        Author author = mapper.toAuthorEntity(dto.author());

        Category category = new Category();
        category.setSlug("java");
        category.setTitle("Java");

        // Act
        Publication publication = mapper.toPublicationEntity(
            dto, author, Set.of(category)
        );

        // Assert
        assertEquals(dto.title(), publication.getTitle());
        assertEquals(dto.viewsCount(), publication.getViewsCount());

        assertSame(author, publication.getAuthor());
        assertTrue(author.getPublications().contains(publication));

        assertSame(publication, publication.getInfo().getPublication());

        assertTrue(publication.getCategories().contains(category));
        assertTrue(category.getPublications().contains(publication));

        assertNull(publication.getId());
    }

    @Test
    void updatesPublicationWithoutChangingId() {
        // Arrange
        ParsedPublicationDto dto = createDto(100);
        Author author = mapper.toAuthorEntity(dto.author());

        Publication publication = mapper.toPublicationEntity(
            dto, author, Set.of()
        );

        publication.setId(1L);
        publication.getInfo().setId(2L);

        // Act
        mapper.updatePublicationEntity(
            publication, createDto(500), author, Set.of()
        );

        // Assert
        assertEquals(1L, publication.getId());
        assertEquals(2L, publication.getInfo().getId());
        assertEquals(500, publication.getViewsCount());
        assertEquals(1, author.getPublications().size());
    }

    @Test
    void mapsPublicationComments() {
        // Arrange
        ParsedCommentDto commentDto = new ParsedCommentDto(
            "10001",
            "reader",
            LocalDateTime.of(2026, 11, 28, 12, 10),
            "Тестовый комментарий"
        );

        ParsedPublicationDto dto = createDto(
            100, List.of(commentDto)
        );

        Author author = mapper.toAuthorEntity(dto.author());

        // Act
        Publication publication = mapper.toPublicationEntity(
            dto, author, Set.of()
        );

        // Assert
        assertEquals(1, publication.getComments().size());

        Comment comment = publication.getComments().getFirst();

        assertEquals(commentDto.externalId(), comment.getExternalId());
        assertEquals(commentDto.author(), comment.getAuthor());
        assertEquals(commentDto.publishedAt(), comment.getPublishedAt());
        assertEquals(commentDto.text(), comment.getText());

        assertSame(publication, comment.getPublication());
    }

    @Test
    void updatesCommentsWithoutDuplicates() {
        // Arrange
        LocalDateTime date =
            LocalDateTime.of(2026, 11, 28, 12, 10);

        ParsedCommentDto first = new ParsedCommentDto(
            "10001", "reader", date, "Исходный текст"
        );

        ParsedCommentDto updated = new ParsedCommentDto(
            "10001", "reader", date, "Изменённый текст"
        );

        ParsedCommentDto second = new ParsedCommentDto(
            "10002", "reader2", date, "Новый комментарий"
        );

        ParsedPublicationDto dto = createDto(
            100, List.of(first)
        );

        Author author = mapper.toAuthorEntity(dto.author());

        Publication publication = mapper.toPublicationEntity(
            dto, author, Set.of()
        );

        Comment original = publication.getComments().getFirst();
        original.setId(1L);

        // Act
        mapper.updatePublicationEntity(
            publication,
            createDto(200, List.of(updated, second)),
            author,
            Set.of()
        );

        // Assert
        assertEquals(2, publication.getComments().size());

        Comment comment = publication.getComments().getFirst();

        assertSame(original, comment);
        assertEquals(1L, comment.getId());
        assertEquals("Изменённый текст", comment.getText());

        assertEquals(
            "10002",
            publication.getComments().get(1).getExternalId()
        );
    }

    @Test
    void rejectsChangingPublicationAuthor() {
        // Arrange
        ParsedPublicationDto dto = createDto(100);
        Author author = mapper.toAuthorEntity(dto.author());
        author.setId(1L);
        Author other = new Author();
        other.setId(2L);
        Publication publication = mapper.toPublicationEntity(dto, author, Set.of());

        // Act / Assert
        assertThrows(IllegalArgumentException.class, () ->
            mapper.updatePublicationEntity(publication, createDto(200), other, Set.of()));
        assertSame(author, publication.getAuthor());
        assertEquals(100, publication.getViewsCount());
    }

    @Test
    void removesOldCategoryWhenUpdatingPublication() {
        // Arrange
        ParsedPublicationDto dto = createDto(100);
        Author author = mapper.toAuthorEntity(dto.author());
        Category oldCategory = new Category();
        Category newCategory = new Category();
        Publication publication = mapper.toPublicationEntity(dto, author, Set.of(oldCategory));

        // Act
        mapper.updatePublicationEntity(publication, dto, author, Set.of(newCategory));

        // Assert
        assertEquals(Set.of(newCategory), publication.getCategories());
        assertFalse(oldCategory.getPublications().contains(publication));
        assertTrue(newCategory.getPublications().contains(publication));
    }
}