package ru.habr.hibernate.example.service;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;

import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.entity.Category;
import ru.habr.hibernate.example.mapper.PublicationMapper;
import ru.habr.hibernate.example.repository.AuthorRepository;
import ru.habr.hibernate.example.repository.CategoryRepository;
import ru.habr.hibernate.example.repository.PublicationRepository;

import java.util.List;
import java.util.Set;

public class HabrSyncService {

    private static final Logger logger =
        LogManager.getLogger(HabrSyncService.class);

    private final SessionFactory sessionFactory;
    private final PublicationRepository publicationRepository;
    private final PublicationMapper mapper;

    private final AuthorService authorService;
    private final CategoryService categoryService;

    public HabrSyncService(
        SessionFactory sessionFactory,
        AuthorRepository authorRepository,
        CategoryRepository categoryRepository,
        PublicationRepository publicationRepository,
        PublicationMapper mapper) {

        this.sessionFactory = sessionFactory;
        this.publicationRepository = publicationRepository;
        this.mapper = mapper;

        authorService = new AuthorService(authorRepository, mapper);
        categoryService = new CategoryService(categoryRepository, mapper);
    }

    public int saveOrUpdateArticles(List<ParsedPublicationDto> articles) {
        int saved = 0;

        for (ParsedPublicationDto article : articles) {
            if (saveOrUpdateSingleArticle(article)) {
                saved++;
            }
        }

        return saved;
    }

    private boolean saveOrUpdateSingleArticle(ParsedPublicationDto dto) {
        Transaction transaction = null;

        try {
            Session session = sessionFactory.getCurrentSession();
            transaction = session.beginTransaction();

            Author author = authorService.saveOrUpdate(dto.author());

            Set<Category> categories =
                categoryService.saveOrUpdate(dto.categories());

            publicationRepository.findByFullTextUrl(dto.fullTextUrl())
                .ifPresentOrElse(
                    publication ->
                        mapper.updatePublicationEntity(
                            publication, dto, author, categories
                        ),
                    () -> publicationRepository.save(
                        mapper.toPublicationEntity(
                            dto, author, categories
                        )
                    )
                );

            transaction.commit();

            logger.info("Статья синхронизирована: {}", dto.fullTextUrl());

            return true;

        } catch (Exception e) {
            if (transaction != null && transaction.isActive()) {
                transaction.rollback();
            }

            logger.error(
                "Ошибка синхронизации статьи: {}",
                dto.fullTextUrl(), e
            );

            return false;
        }
    }
}