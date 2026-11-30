package ru.habr.hibernate.example.entity;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class EntityTest {

    private <T> void checkEquality(Supplier<T> create, BiConsumer<T, Long> setId) {
        // Arrange
        T first = create.get();
        T second = create.get();
        Set<T> entities = new HashSet<>();
        entities.add(first);
        int initialHash = first.hashCode();

        // Assert: несохранённые сущности различны
        assertTrue(first.equals(first));
        assertFalse(first.equals(null));
        assertNotEquals(first, new Object());
        assertNotEquals(first, second);

        // Act: присваиваем идентификаторы
        setId.accept(first, 1L);
        setId.accept(second, 2L);
        assertNotEquals(first, second);
        setId.accept(second, 1L);

        // Assert: один ID — одна сущность, хеш стабилен
        assertEquals(first, second);
        assertEquals(second, first);
        assertEquals(initialHash, first.hashCode());
        assertEquals(first.hashCode(), second.hashCode());
        assertTrue(entities.contains(second));
    }

    @Test
    void authorEquality() {
        checkEquality(Author::new, Author::setId);
    }

    @Test
    void categoryEquality() {
        checkEquality(Category::new, Category::setId);
    }

    @Test
    void publicationEquality() {
        checkEquality(Publication::new, Publication::setId);
    }

    @Test
    void infoEquality() {
        checkEquality(Info::new, Info::setId);
    }

    @Test
    void commentEquality() {
        checkEquality(Comment::new, Comment::setId);
    }

    @Test
    void replacesAndClearsPublicationInfo() {
        // Arrange
        Publication publication = new Publication();
        Info first = new Info();
        Info second = new Info();

        // Act / Assert
        publication.setInfo(first);
        publication.setInfo(first);
        assertSame(publication, first.getPublication());
        publication.setInfo(second);
        assertNull(first.getPublication());
        assertSame(second, publication.getInfo());
        assertSame(publication, second.getPublication());
        publication.setInfo(null);
        assertNull(publication.getInfo());
        assertNull(second.getPublication());
        publication.setInfo(null);
    }

    @Test
    void keepsBothSidesOfRelationsConsistent() {
        // Arrange
        Author author = new Author();
        Publication publication = new Publication();
        Category category = new Category();
        Comment comment = new Comment();

        // Act / Assert
        author.addPublication(publication);
        author.addPublication(publication);
        assertEquals(1, author.getPublications().size());
        assertSame(author, publication.getAuthor());
        publication.addCategory(category);
        publication.addCategory(category);
        assertEquals(Set.of(category), publication.getCategories());
        assertEquals(Set.of(publication), category.getPublications());
        publication.addComment(comment);
        assertSame(publication, comment.getPublication());

        publication.removeComment(comment);
        publication.removeComment(comment);
        assertTrue(publication.getComments().isEmpty());
        assertNull(comment.getPublication());
        publication.removeCategory(category);
        assertTrue(category.getPublications().isEmpty());
        assertTrue(publication.getCategories().isEmpty());
        author.removePublication(publication);
        author.removePublication(publication);
        assertNull(publication.getAuthor());
        assertTrue(author.getPublications().isEmpty());
    }
}
