package ru.habr.hibernate.example;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.h2.tools.Server;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;

import ru.habr.hibernate.example.mapper.PublicationMapper;
import ru.habr.hibernate.example.parser.HabrParser;
import ru.habr.hibernate.example.parser.MockHabrParser;
import ru.habr.hibernate.example.repository.AuthorRepository;
import ru.habr.hibernate.example.repository.CategoryRepository;
import ru.habr.hibernate.example.repository.PublicationRepository;
import ru.habr.hibernate.example.scheduler.SyncScheduler;
import ru.habr.hibernate.example.service.HabrSyncService;

import java.sql.SQLException;
import java.util.concurrent.TimeUnit;

import ru.habr.hibernate.example.parser.JsoupHabrParser;
import java.util.Arrays;

public class Main {

    private static final Logger logger =
        LogManager.getLogger(Main.class);

    public static void main(String[] args) throws SQLException {
        SessionFactory factory = new Configuration()
            .configure()
            .buildSessionFactory();

        Server webServer;

        try {
            webServer = Server.createWebServer(
                "-web", "-webPort", "8082"
            ).start();
        } catch (SQLException e) {
            factory.close();
            throw e;
        }

        logger.info("H2 консоль: {}", webServer.getURL());

        HabrSyncService service = new HabrSyncService(
            factory,
            new AuthorRepository(factory),
            new CategoryRepository(factory),
            new PublicationRepository(factory),
            new PublicationMapper()
        );

        boolean useMock = Arrays.asList(args).contains("--mock");

        HabrParser parser = useMock
            ? new MockHabrParser()
            : new JsoupHabrParser(1);

        SyncScheduler scheduler = new SyncScheduler(parser, service);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            logger.info("Остановка приложения");

            scheduler.close();
            webServer.stop();
            factory.close();

            logger.info("Ресурсы освобождены");
        }));

        scheduler.start(
            useMock ? 10 : 300,
            TimeUnit.SECONDS
        );
    }
}