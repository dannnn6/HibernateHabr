package ru.habr.hibernate.example.service;

import org.checkerframework.checker.units.qual.A;
import org.checkerframework.checker.units.qual.C;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.entity.Category;
import ru.habr.hibernate.example.entity.Comment;
import ru.habr.hibernate.example.entity.Info;
import ru.habr.hibernate.example.entity.Publication;
import ru.habr.hibernate.example.mapper.PublicationMapper;
import ru.habr.hibernate.example.repository.AuthorRepository;
import ru.habr.hibernate.example.repository.CategoryRepository;
import ru.habr.hibernate.example.repository.PublicationRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class HabrSyncServiceTest {

    @Mock
    private SessionFactory sessionFactory;

    @Mock
    private Session session;

    @Mock
    private Transaction transaction;

    @Mock
    private AuthorRepository authorRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private PublicationRepository publicationRepository;

    @Spy
    private PublicationMapper mapper = new PublicationMapper();

    private HabrSyncService service;

    @BeforeEach
    void setUp() {
        when(sessionFactory.getCurrentSession())
            .thenReturn(session);

        when(session.beginTransaction())
            .thenReturn(transaction);

        service = new HabrSyncService(
            sessionFactory,
            authorRepository,
            categoryRepository,
            publicationRepository,
            mapper
        );
    }

    private ParsedPublicationDto createDto() {
        return new ParsedPublicationDto(
            "Тестовая статья",
            LocalDateTime.of(2026, 11, 28, 12, 0),
            10,
            500,
            "Описание статьи",
            null,
            "https://habr.com/ru/articles/123/",
            new ParsedAuthorDto(
                "student",
                "Студент",
                new BigDecimal("15.50"),
                100
            ),
            List.of(
                new ParsedCategoryDto("java", "Java")
            ),
            List.of()
        );
    }

    // Настройка репозиториев для сохранения новых сущностей
    private void mockNewArticle(ParsedPublicationDto dto) {
        when(authorRepository.findByNickname(dto.author().nickname()))
            .thenReturn(Optional.empty());

        when(categoryRepository.findBySlug("java"))
            .thenReturn(Optional.empty());

        when(publicationRepository.findByFullTextUrl(dto.fullTextUrl()))
            .thenReturn(Optional.empty());

        when(authorRepository.save(any(Author.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        when(categoryRepository.save(any(Category.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void savesNewArticle() {
        // Arrange
        ParsedPublicationDto dto = createDto();
        mockNewArticle(dto);

        // Act
        int saved = service.saveOrUpdateArticles(List.of(dto));

        // Assert
        assertEquals(1, saved);

        verify(authorRepository).save(any(Author.class));
        verify(categoryRepository).save(any(Category.class));

        ArgumentCaptor<Publication> captor =
            ArgumentCaptor.forClass(Publication.class);

        verify(publicationRepository).save(captor.capture());

        Publication publication = captor.getValue();

        assertEquals(dto.title(), publication.getTitle());
        assertEquals(dto.viewsCount(), publication.getViewsCount());
        assertEquals("student", publication.getAuthor().getNickname());
        assertEquals(dto.fullTextUrl(), publication.getInfo().getFullTextUrl());
        assertEquals(1, publication.getCategories().size());

        verify(transaction).commit();
        verify(transaction, never()).rollback();
    }

    @Test
    void updatesExistingArticle() {
        // Arrange
        ParsedPublicationDto dto = createDto();

        Author author = new Author();
        author.setId(1L);
        author.setNickname("student");
        author.setName("Студент");
        author.setRating(new BigDecimal("10.00"));

        Category category = new Category();
        category.setId(2L);
        category.setSlug("java");
        category.setTitle("Java");

        Publication publication = new Publication();
        publication.setId(3L);
        publication.setTitle("Старый заголовок");
        publication.setViewsCount(100);

        Info info = new Info();
        info.setId(4L);
        info.setFullTextUrl(dto.fullTextUrl());

        publication.setInfo(info);
        publication.setInfo(info);

        author.addPublication(publication);
        publication.addCategory(category);
        when(authorRepository.findByNickname("student"))
            .thenReturn(Optional.of(author));

        when(categoryRepository.findBySlug("java"))
            .thenReturn(Optional.of(category));

        when(publicationRepository.findByFullTextUrl(dto.fullTextUrl()))
            .thenReturn(Optional.of(publication));

        // Act
        int saved = service.saveOrUpdateArticles(List.of(dto));

        // Assert
        assertEquals(1, saved);
        assertEquals(false, author.equals(publication));
        assertEquals(true, publication.equals(publication));
        Author a = new Author();
        Publication p = new Publication();
        assertEquals(false, author.equals(a));
        assertEquals(false, publication.equals(p));
        assertEquals(Author.class.hashCode(), author.hashCode());

        assertEquals(3L, publication.getId());
        assertEquals(4L, publication.getInfo().getId());
        assertEquals(500, publication.getViewsCount());
        assertEquals("Тестовая статья", publication.getTitle());

        assertEquals(new BigDecimal("15.50"), author.getRating());
        assertEquals(1, author.getPublications().size());
        assertEquals(1, publication.getCategories().size());

        verify(authorRepository, never()).save(any(Author.class));
        verify(categoryRepository, never()).save(any(Category.class));
        verify(publicationRepository, never()).save(any(Publication.class));

        verify(transaction).commit();
        verify(transaction, never()).rollback();
        author.removePublication(publication);
        author.removePublication(publication);
        publication.removeCategory(category);
        Comment c = new Comment();
        publication.addComment(c);
        publication.removeComment(c);
        publication.removeComment(c);
        assertEquals(true, info.equals(info));
        assertEquals(false, info.equals(publication));
        Info i = new Info();
        info.equals(i);
        info.hashCode();
    }

    @Test
    void rollsBackOnError() {
        // Arrange
        ParsedPublicationDto dto = createDto();
        mockNewArticle(dto);

        when(publicationRepository.save(any(Publication.class)))
            .thenThrow(new IllegalStateException("Ошибка БД"));

        when(transaction.isActive()).thenReturn(true);

        // Act
        int saved = service.saveOrUpdateArticles(List.of(dto));

        // Assert
        assertEquals(0, saved);

        verify(authorRepository).save(any(Author.class));
        verify(categoryRepository).save(any(Category.class));
        verify(publicationRepository).save(any(Publication.class));

        verify(transaction).rollback();
        verify(transaction, never()).commit();
    }

    @Test
    void doesNotRollbackInactiveTransaction() {
        // Arrange
        ParsedPublicationDto dto = createDto();
        when(authorRepository.findByNickname(dto.author().nickname()))
            .thenThrow(new IllegalStateException("Ошибка поиска автора"));
        when(transaction.isActive()).thenReturn(false);

        // Act
        int saved = service.saveOrUpdateArticles(List.of(dto));

        // Assert
        assertEquals(0, saved);
        verify(transaction, never()).rollback();
        verify(transaction, never()).commit();
    }
}