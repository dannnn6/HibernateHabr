# HibernateHabr

[![Java CI](https://github.com/dannnn6/HibernateHabr/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/dannnn6/HibernateHabr/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-25-orange)
![Hibernate](https://img.shields.io/badge/Hibernate-7.4-59666C)
![PostgreSQL](https://img.shields.io/badge/Database-PostgreSQL-336791)
[![Coverage](https://img.shields.io/badge/Coverage-Report-blue)](https://dannnn6.github.io/HibernateHabr/)

- [Отчёт покрытия JaCoCo](https://dannnn6.github.io/HibernateHabr/)
- [Результаты CI](https://github.com/dannnn6/HibernateHabr/actions)

Лабораторная работа № 5 по дисциплинам «Введение в Java-технологии» и «Тестирование ПО».

Приложение периодически получает публикации с Хабра и сохраняет их вместе с авторами, рубриками, ссылками и комментариями в базу данных. При повторной синхронизации существующие записи обновляются.

## Структура проекта

Основной код находится в `src/main/java/ru/habr/hibernate/example`.

| Пакет | Назначение |
| --- | --- |
| [`dto`](src/main/java/ru/habr/hibernate/example/dto) | Данные, полученные парсером |
| [`entity`](src/main/java/ru/habr/hibernate/example/entity) | Сущности Hibernate и связи между ними |
| [`mapper`](src/main/java/ru/habr/hibernate/example/mapper) | Преобразование DTO в сущности |
| [`parser`](src/main/java/ru/habr/hibernate/example/parser) | Настоящий и имитационный парсеры |
| [`repository`](src/main/java/ru/habr/hibernate/example/repository) | Работа с базой данных |
| [`service`](src/main/java/ru/habr/hibernate/example/service) | Синхронизация и управление транзакциями |
| [`scheduler`](src/main/java/ru/habr/hibernate/example/scheduler) | Периодическое выполнение синхронизации |

`Main` создаёт компоненты приложения, выбирает режим работы и освобождает ресурсы при остановке. Конфигурации Hibernate и Log4j2 находятся в [`src/main/resources`](src/main/resources).

## Запуск

Для работы необходимы JDK 25 и Maven. По умолчанию используется PostgreSQL (`localhost:5432/habrdb`, пользователь `habr_user`). Пароль передаётся через переменную окружения `HABR_DB_PASSWORD`.

Запуск с H2 и тестовыми данными, без обращения к Хабру:

```powershell
mvn compile exec:java "-Dexec.args=--h2 --mock"
```

Запуск с PostgreSQL (сначала задайте пароль в окружении):

```powershell
$env:HABR_DB_PASSWORD = "ваш_пароль"
mvn compile exec:java
```

| Аргументы | СУБД | Парсер |
| --- | --- | --- |
| Без аргументов | PostgreSQL | JsoupHabrParser |
| `--mock` | PostgreSQL | MockHabrParser |
| `--h2` | H2 | JsoupHabrParser |
| `--h2 --mock` | H2 | MockHabrParser |

Интервал синхронизации - 5 минут, в режиме Mock - 10 секунд (после завершения предыдущего цикла). В режиме H2 консоль доступна на [localhost:8082](http://localhost:8082): JDBC URL `jdbc:h2:mem:habrdb;DB_CLOSE_DELAY=-1`, логин и пароль `user`.

## Тестирование

Тесты на JUnit 5 находятся в [`src/test/java`](src/test/java/ru/habr/hibernate/example). Для изоляции зависимостей используется Mockito, для интеграционных тестов — отдельная in-memory база H2. Парсер проверяется на сохранённых HTML-страницах без HTTP-запросов.

| Пакет / класс | Сценарии |
| --- | --- |
| [`MainTest`](src/test/java/ru/habr/hibernate/example/README.md) | Выбор режима и завершение работы |
| [`entity`](src/test/java/ru/habr/hibernate/example/entity) | Связи, equals и hashCode |
| [`mapper`](src/test/java/ru/habr/hibernate/example/mapper) | Создание и обновление сущностей |
| [`service`](src/test/java/ru/habr/hibernate/example/service) | Синхронизация, commit и rollback |
| [`integration`](src/test/java/ru/habr/hibernate/example/integration) | Сохранение и обновление данных в H2 |
| [`parser`](src/test/java/ru/habr/hibernate/example/parser) | HTML, JSON и обработка ошибок |
| [`scheduler`](src/test/java/ru/habr/hibernate/example/scheduler) | Повторные запуски и устойчивость к сбоям |

```powershell
mvn clean verify
```

Результаты JUnit сохраняются в `target/surefire-reports`, отчёт JaCoCo — в `target/site/jacoco/index.html`.

По результатам сохранённой сборки от 30.11.2026: **59 тестовых запусков, все успешны; покрытие строк — 99,21%, ветвей — 100%.**
