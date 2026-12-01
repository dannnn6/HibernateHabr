# Репозитории

`BaseRepository<T, ID>` содержит общие операции сохранения, обновления, поиска и удаления. `AuthorRepository`, `CategoryRepository` и `PublicationRepository` дополняют их запросами по никнейму, slug и URL. Репозитории работают в текущей Hibernate Session; транзакциями управляет сервис.
