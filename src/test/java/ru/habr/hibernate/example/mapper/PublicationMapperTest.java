package ru.habr.hibernate.example.mapper;

import org.junit.jupiter.api.Test;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.entity.Category;
import ru.habr.hibernate.example.entity.Publication;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PublicationMapperTest {

    private final PublicationMapper mapper = new PublicationMapper();

    private ParsedPublicationDto createDto(int views) {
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
            List.of()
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
}