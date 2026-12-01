# Тестирование маппера

В `PublicationMapperTest` создаются DTO и обычные Java-объекты без Hibernate и базы данных.

| Тест | Что проверяется |
| --- | --- |
| `createsPublicationWithRelations` | Создание публикации и двусторонних связей |
| `updatesPublicationWithoutChangingId` | Обновление полей без потери первичного ключа |
| `mapsPublicationComments` | Перенос полей комментария и связь с публикацией |
| `updatesCommentsWithoutDuplicates` | Обновление текста и добавление нового комментария без дубликатов |
| `rejectsChangingPublicationAuthor` | Запрет смены автора существующей публикации |
| `removesOldCategoryWhenUpdatingPublication` | Удаление устаревшей рубрики |

Запуск: `mvn "-Dtest=PublicationMapperTest" test`. Результат: 6 успешных тестов.
