package ru.habr.hibernate.example.scheduler;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import ru.habr.hibernate.example.parser.HabrParser;
import ru.habr.hibernate.example.service.HabrSyncService;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class SyncScheduler implements AutoCloseable {

    private static final Logger logger =
        LogManager.getLogger(SyncScheduler.class);

    private final ScheduledExecutorService executor;

    private final HabrParser parser;
    private final HabrSyncService service;

    public SyncScheduler(HabrParser parser, HabrSyncService service) {
        this(parser, service, Executors.newSingleThreadScheduledExecutor());
    }

    SyncScheduler(HabrParser parser, HabrSyncService service,
                  ScheduledExecutorService executor) {
        this.parser = parser;
        this.service = service;
        this.executor = executor;
    }

    public void start(long interval, TimeUnit unit) {
        logger.info(
            "Используется парсер: {}",
            parser.getClass().getSimpleName()
        );

        executor.scheduleWithFixedDelay(
            this::sync, 0, interval, unit
        );
    }

    private void sync() {
        try {
            List<ParsedPublicationDto> articles = parser.parseArticles();

            if (articles.isEmpty()) {
                logger.info("Новых данных не получено");
            } else {
                int saved = service.saveOrUpdateArticles(articles);

                logger.info(
                    "Получено статей: {}, сохранено: {}",
                    articles.size(), saved
                );
            }

        } catch (Exception e) {
            logger.error("Ошибка задачи синхронизации", e);
        }
    }

    @Override
    public void close() {
        executor.shutdown();

        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}