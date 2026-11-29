package ru.habr.hibernate.example.parser;

import ru.habr.hibernate.example.dto.ParsedPublicationDto;

import java.util.List;

public interface HabrParser {

    List<ParsedPublicationDto> parseArticles();
}