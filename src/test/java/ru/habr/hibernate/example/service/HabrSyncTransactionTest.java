package ru.habr.hibernate.example.service;

import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import ru.habr.hibernate.example.mapper.PublicationMapper;
import ru.habr.hibernate.example.parser.MockHabrParser;
import ru.habr.hibernate.example.repository.AuthorRepository;
import ru.habr.hibernate.example.repository.CategoryRepository;
import ru.habr.hibernate.example.repository.PublicationRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HabrSyncTransactionTest {

    @Test
    void handlesFailureBeforeTransactionStarts() {
        // Arrange
        SessionFactory factory = mock(SessionFactory.class);
        AuthorRepository authors = mock(AuthorRepository.class);
        CategoryRepository categories = mock(CategoryRepository.class);
        PublicationRepository publications = mock(PublicationRepository.class);
        HabrSyncService service = new HabrSyncService(factory, authors,
            categories, publications, new PublicationMapper());
        when(factory.getCurrentSession()).thenThrow(new IllegalStateException("Нет сессии"));

        // Act
        int saved = service.saveOrUpdateArticles(new MockHabrParser().parseArticles());

        // Assert
        assertEquals(0, saved);
        verify(factory, times(2)).getCurrentSession();
        verifyNoInteractions(authors, categories, publications);
    }
}
