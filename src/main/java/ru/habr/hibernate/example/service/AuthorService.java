package ru.habr.hibernate.example.service;

import ru.habr.hibernate.example.dto.ParsedPublicationDto.ParsedAuthorDto;
import ru.habr.hibernate.example.entity.Author;
import ru.habr.hibernate.example.mapper.PublicationMapper;
import ru.habr.hibernate.example.repository.AuthorRepository;

public class AuthorService {

    private final AuthorRepository repository;
    private final PublicationMapper mapper;

    public AuthorService(AuthorRepository repository,
                         PublicationMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public Author saveOrUpdate(ParsedAuthorDto dto) {
        return repository.findByNickname(dto.nickname())
            .map(author -> {
                mapper.updateAuthorEntity(author, dto);
                return author;
            })
            .orElseGet(() ->
                repository.save(mapper.toAuthorEntity(dto))
            );
    }
}