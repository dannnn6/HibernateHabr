package ru.habr.hibernate.example.service;

import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedCategoryDto;
import ru.habr.hibernate.example.entity.Category;
import ru.habr.hibernate.example.mapper.PublicationMapper;
import ru.habr.hibernate.example.repository.CategoryRepository;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CategoryService {

    private final CategoryRepository repository;
    private final PublicationMapper mapper;

    public CategoryService(CategoryRepository repository,
                           PublicationMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public Set<Category> saveOrUpdate(List<ParsedCategoryDto> items) {
        Set<Category> categories = new HashSet<>();

        for (ParsedCategoryDto dto : items) {
            Category category = repository.findBySlug(dto.slug())
                .map(existing -> {
                    mapper.updateCategoryEntity(existing, dto);
                    return existing;
                })
                .orElseGet(() ->
                    repository.save(mapper.toCategoryEntity(dto))
                );

            categories.add(category);
        }

        return categories;
    }
}