package ru.habr.hibernate.example.mapper;

import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.entity.Category;
import ru.habr.hibernate.example.entity.Info;
import ru.habr.hibernate.example.entity.Publication;

import java.util.HashSet;
import java.util.Set;

public class PublicationMapper {

    public Author toAuthorEntity(ParsedAuthorDto dto) {
        Author author = new Author();
        updateAuthorEntity(author, dto);
        return author;
    }

    public void updateAuthorEntity(Author author,
                                   ParsedAuthorDto dto) {
        author.setNickname(dto.nickname());
        author.setName(dto.name());
        author.setRating(dto.rating());
        author.setFollowersCount(dto.followersCount());
    }

    public Category toCategoryEntity(ParsedCategoryDto dto) {
        Category category = new Category();
        updateCategoryEntity(category, dto);
        return category;
    }

    public void updateCategoryEntity(Category category,
                                     ParsedCategoryDto dto) {
        category.setSlug(dto.slug());
        category.setTitle(dto.title());
    }

    public Publication toPublicationEntity(
        ParsedPublicationDto dto,
        Author author,
        Set<Category> categories) {

        Publication publication = new Publication();

        updatePublicationEntity(publication, dto, author, categories);

        return publication;
    }

    public void updatePublicationEntity(
        Publication publication,
        ParsedPublicationDto dto,
        Author author,
        Set<Category> categories) {

        if (publication.getAuthor() != null
            && !publication.getAuthor().equals(author)) {
            throw new IllegalArgumentException(
                "Изменился автор публикации: " + dto.fullTextUrl()
            );
        }

        publication.setTitle(dto.title());
        publication.setPublishedAt(dto.publishedAt());
        publication.setReadingTime(dto.readingTime());
        publication.setViewsCount(dto.viewsCount());
        publication.setPreviewText(dto.previewText());

        Info info = publication.getInfo();

        if (info == null) {
            info = new Info();
            publication.setInfo(info);
        }

        info.setImageUrl(dto.imageUrl());
        info.setFullTextUrl(dto.fullTextUrl());

        author.addPublication(publication);

        Set<Category> oldCategories =
            new HashSet<>(publication.getCategories());

        for (Category category : oldCategories) {
            if (!categories.contains(category)) {
                publication.removeCategory(category);
            }
        }

        for (Category category : categories) {
            publication.addCategory(category);
        }
    }
}