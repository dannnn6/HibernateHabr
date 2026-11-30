package ru.habr.hibernate.example.integration;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.entity.Info;
import ru.habr.hibernate.example.entity.Publication;
import ru.habr.hibernate.example.mapper.PublicationMapper;
import ru.habr.hibernate.example.repository.AuthorRepository;
import ru.habr.hibernate.example.repository.CategoryRepository;
import ru.habr.hibernate.example.repository.PublicationRepository;
import ru.habr.hibernate.example.service.HabrSyncService;
import ru.habr.hibernate.example.entity.Comment;
import ru.habr.hibernate.example.entity.Category;
import ru.habr.hibernate.example.parser.MockHabrParser;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class HabrSyncIntegrationTest {

    private SessionFactory sessionFactory;

    private AuthorRepository authorRepository;
    private CategoryRepository categoryRepository;
    private PublicationRepository publicationRepository;
    private HabrSyncService service;

    @BeforeEach
    void setUp() {
        sessionFactory = new Configuration()
            .configure()
            .buildSessionFactory();

        authorRepository = new AuthorRepository(sessionFactory);
        categoryRepository = new CategoryRepository(sessionFactory);
        publicationRepository = new PublicationRepository(sessionFactory);

        service = new HabrSyncService(
            sessionFactory,
            authorRepository,
            categoryRepository,
            publicationRepository,
            new PublicationMapper()
        );
    }

    @AfterEach
    void tearDown() {
        if (sessionFactory != null) {
            sessionFactory.close();
        }
    }

    private ParsedPublicationDto createDto(
        String title,
        String url,
        int views,
        String rating,
        List<ParsedCategoryDto> categories) {

        return new ParsedPublicationDto(
            title,
            LocalDateTime.of(2026, 11, 28, 12, 0),
            10,
            views,
            "Описание статьи",
            null,
            url,
            new ParsedAuthorDto(
                "student",
                "Студент",
                new BigDecimal(rating),
                100
            ),
            categories,
            List.of()
        );
    }

    private long countRows(Session session, String table) {
        return session.createNativeQuery(
            "SELECT COUNT(*) FROM " + table,
            Long.class
        ).getSingleResult();
    }

    private void assertTableCounts(
        Session session,
        long publications,
        long authors,
        long categories,
        long infos,
        long links) {

        assertEquals(publications, countRows(session, "publications"));
        assertEquals(authors, countRows(session, "authors"));
        assertEquals(categories, countRows(session, "categories"));
        assertEquals(infos, countRows(session, "infos"));
        assertEquals(links, countRows(session, "publication_categories"));
    }

    @Test
    void insertsArticlesWithoutDuplicates() {
        // Arrange
        ParsedCategoryDto java =
            new ParsedCategoryDto("java", "Java");

        ParsedCategoryDto programming =
            new ParsedCategoryDto("programming", "Программирование");

        ParsedPublicationDto first = createDto(
            "Первая статья",
            "https://habr.com/ru/articles/1001/",
            100,
            "10.50",
            List.of(java, programming)
        );

        ParsedPublicationDto second = createDto(
            "Вторая статья",
            "https://habr.com/ru/articles/1002/",
            200,
            "10.50",
            List.of(java)
        );

        // Act
        int saved = service.saveOrUpdateArticles(List.of(first, second));

        // Assert
        assertEquals(2, saved);

        Session session = sessionFactory.getCurrentSession();
        Transaction transaction = session.beginTransaction();

        try {
            assertTableCounts(session, 2, 1, 2, 2, 3);

            Publication publication = publicationRepository
                .findByFullTextUrl(first.fullTextUrl())
                .orElseThrow();

            assertEquals("Первая статья", publication.getTitle());
            assertEquals(100, publication.getViewsCount());
            assertEquals("student", publication.getAuthor().getNickname());
            assertEquals(2, publication.getCategories().size());

            Author author = authorRepository
                .findByNickname("student")
                .orElseThrow();

            assertEquals(2, author.getPublications().size());

            transaction.commit();
        } finally {
            if (transaction.isActive()) {
                transaction.rollback();
            }
        }
    }

    @Test
    void updatesExistingArticleWithoutDuplicates() {
        // Arrange
        String url = "https://habr.com/ru/articles/1001/";

        List<ParsedCategoryDto> categories = List.of(
            new ParsedCategoryDto("java", "Java")
        );

        ParsedPublicationDto first = createDto(
            "Тестовая статья",
            url,
            100,
            "10.50",
            categories
        );

        ParsedPublicationDto updated = createDto(
            "Тестовая статья",
            url,
            500,
            "15.75",
            categories
        );

        assertEquals(1, service.saveOrUpdateArticles(List.of(first)));

        Long publicationId;
        Long infoId;
        Long authorId;

        Session session = sessionFactory.getCurrentSession();
        Transaction transaction = session.beginTransaction();

        try {
            Publication publication = publicationRepository
                .findByFullTextUrl(url)
                .orElseThrow();

            publicationId = publication.getId();
            infoId = publication.getInfo().getId();
            authorId = publication.getAuthor().getId();

            transaction.commit();
        } finally {
            if (transaction.isActive()) {
                transaction.rollback();
            }
        }

        // Act
        int saved = service.saveOrUpdateArticles(List.of(updated));

        // Assert
        assertEquals(1, saved);

        session = sessionFactory.getCurrentSession();
        transaction = session.beginTransaction();

        try {
            Publication publication = publicationRepository
                .findByFullTextUrl(url)
                .orElseThrow();

            assertEquals(publicationId, publication.getId());
            assertEquals(infoId, publication.getInfo().getId());
            assertEquals(authorId, publication.getAuthor().getId());

            assertEquals(500, publication.getViewsCount());

            assertEquals(
                new BigDecimal("15.75"),
                publication.getAuthor().getRating()
            );

            assertTableCounts(session, 1, 1, 1, 1, 1);

            transaction.commit();
        } finally {
            if (transaction.isActive()) {
                transaction.rollback();
            }
        }
    }

    @Test
    void rollsBackTransactionOnInvalidData() {
        // Arrange
        ParsedPublicationDto dto = createDto(
            null,
            "https://habr.com/ru/articles/1001/",
            100,
            "10.50",
            List.of(
                new ParsedCategoryDto("java", "Java")
            )
        );

        // Act
        int saved = service.saveOrUpdateArticles(List.of(dto));

        // Assert
        assertEquals(0, saved);

        Session session = sessionFactory.getCurrentSession();
        Transaction transaction = session.beginTransaction();

        try {
            assertTableCounts(session, 0, 0, 0, 0, 0);

            transaction.commit();
        } finally {
            if (transaction.isActive()) {
                transaction.rollback();
            }
        }
    }

    @Test
    void publicationRemainsInHashSetAfterPersist() {
        // Arrange
        Author author = new Author();
        author.setNickname("student");
        author.setName("Студент");

        Publication publication = new Publication();
        publication.setTitle("Тестовая статья");

        Info info = new Info();
        info.setFullTextUrl("https://habr.com/ru/articles/1001/");

        publication.setInfo(info);

        Set<Publication> publications = new HashSet<>();
        publications.add(publication);

        assertNull(publication.getId());
        assertTrue(publications.contains(publication));

        int initialHashCode = publication.hashCode();

        // Act
        Session session = sessionFactory.getCurrentSession();
        Transaction transaction = session.beginTransaction();

        try {
            authorRepository.save(author);
            author.addPublication(publication);

            publicationRepository.save(publication);

            session.flush();
            transaction.commit();
        } finally {
            if (transaction.isActive()) {
                transaction.rollback();
            }
        }

        // Assert
        assertNotNull(publication.getId());
        assertEquals(initialHashCode, publication.hashCode());
        assertTrue(publications.contains(publication));
        assertTrue(publications.remove(publication));
        assertTrue(publications.isEmpty());
    }

    @Test
    void savesAndUpdatesCommentsWithoutDuplicates() {
        // Arrange
        MockHabrParser parser = new MockHabrParser();

        // Act
        assertEquals(2, service.saveOrUpdateArticles(
            parser.parseArticles()
        ));

        assertEquals(2, service.saveOrUpdateArticles(
            parser.parseArticles()
        ));

        // Assert
        Session session = sessionFactory.getCurrentSession();
        Transaction transaction = session.beginTransaction();

        try {
            assertEquals(1, countRows(session, "comments"));

            Publication publication = publicationRepository
                .findByFullTextUrl(
                    "https://habr.com/ru/articles/1001/"
                )
                .orElseThrow();

            assertEquals(1, publication.getComments().size());

            Comment comment = publication.getComments().getFirst();

            assertNotNull(comment.getId());
            assertEquals("10001", comment.getExternalId());
            assertEquals("reader", comment.getAuthor());

            assertEquals(
                "Тестовый комментарий. Итерация: 2",
                comment.getText()
            );

            assertSame(publication, comment.getPublication());

            transaction.commit();

        } finally {
            if (transaction.isActive()) {
                transaction.rollback();
            }
        }
    }

    @Test
    void readsUpdatesAndDeletesCategories() {
        // Arrange
        Category first = new Category();
        first.setSlug("java");
        first.setTitle("Java");
        Category second = new Category();
        second.setSlug("testing");
        second.setTitle("Testing");

        Session session = sessionFactory.getCurrentSession();
        Transaction transaction = session.beginTransaction();
        try {
            categoryRepository.save(first);
            categoryRepository.save(second);
            transaction.commit();
        } finally {
            if (transaction.isActive()) {
                transaction.rollback();
            }
        }

        // Act / Assert: first and second are detached now
        first.setTitle("Updated Java");
        session = sessionFactory.getCurrentSession();
        transaction = session.beginTransaction();
        try {
            Category updated = categoryRepository.update(first);
            assertNotSame(first, updated);
            assertEquals("Updated Java", categoryRepository.findById(first.getId()).orElseThrow().getTitle());
            assertEquals(2, categoryRepository.findAll().size());

            categoryRepository.delete(second);
            categoryRepository.delete(updated);
            transaction.commit();
        } finally {
            if (transaction.isActive()) {
                transaction.rollback();
            }
        }

        session = sessionFactory.getCurrentSession();
        transaction = session.beginTransaction();
        try {
            assertTrue(categoryRepository.findAll().isEmpty());
            assertTrue(categoryRepository.findById(first.getId()).isEmpty());
            transaction.commit();
        } finally {
            if (transaction.isActive()) {
                transaction.rollback();
            }
        }
    }

    @Test
    void readsPublicationsWithDetails() {
        // Arrange
        assertEquals(2, service.saveOrUpdateArticles(new MockHabrParser().parseArticles()));
        Session session = sessionFactory.getCurrentSession();
        Transaction transaction = session.beginTransaction();
        List<Publication> publications;
        try {
            // Act
            publications = publicationRepository.findAllWithDetails();
            transaction.commit();
        } finally {
            if (transaction.isActive()) {
                transaction.rollback();
            }
        }

        // Assert: связи уже загружены, сессия закрыта
        assertEquals(2, publications.size());
        Publication first = publications.stream()
            .filter(item -> item.getInfo().getFullTextUrl().endsWith("/1001/"))
            .findFirst().orElseThrow();
        assertEquals("student", first.getAuthor().getNickname());
        assertEquals(2, first.getCategories().size());
    }
}