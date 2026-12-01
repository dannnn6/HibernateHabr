# Конфигурация приложения

- `hibernate.cfg.xml` — PostgreSQL, режим обновления схемы `update`; пароль передаётся из `HABR_DB_PASSWORD`.
- `hibernate-h2.cfg.xml` — временная база H2 `habrdb`, режим `create-drop`.
- `log4j2.xml` — вывод в консоль, сообщения INFO в `logs/success.log`, предупреждения и ошибки в `logs/error.log`.
