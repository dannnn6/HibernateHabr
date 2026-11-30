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
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import ru.habr.hibernate.example.parser.JsoupHabrParser;
import java.util.Arrays;

public class Main {

    private static final Logger logger =
        LogManager.getLogger(Main.class);

    static void main(String[] args) throws SQLException {
        start(args, System.getenv("HABR_DB_PASSWORD"),
            Runtime.getRuntime()::addShutdownHook);
    }

    static void start(String[] args, String password,
                      Consumer<Thread> registerShutdownHook) throws SQLException {
        List<String> options = Arrays.asList(args);

        boolean useH2 = options.contains("--h2");
        boolean useMock = options.contains("--mock");

        Configuration configuration = new Configuration()
            .configure(useH2
                ? "hibernate-h2.cfg.xml"
                : "hibernate.cfg.xml");

        if (!useH2) {
            if (password == null || password.isBlank()) {
                throw new IllegalStateException(
                    "Не задана переменная HABR_DB_PASSWORD"
                );
            }

            configuration.setProperty(
                "hibernate.connection.password",
                password
            );
        }

        SessionFactory factory = configuration.buildSessionFactory();

        HabrParser parser = useMock
            ? new MockHabrParser()
            : new JsoupHabrParser(1);

        long interval = useMock ? 10 : 300;

        Server webServer;

        try {
            webServer = useH2
                ? Server.createWebServer(
                "-web", "-webPort", "8082"
            ).start()
                : null;

        } catch (SQLException e) {
            factory.close();
            throw e;
        }

        if (webServer != null) {
            logger.info("H2 консоль: {}", webServer.getURL());
        }

        logger.info("Используется СУБД: {}",
            useH2 ? "H2" : "PostgreSQL");

        HabrSyncService service = new HabrSyncService(
            factory,
            new AuthorRepository(factory),
            new CategoryRepository(factory),
            new PublicationRepository(factory),
            new PublicationMapper()
        );

        SyncScheduler scheduler = new SyncScheduler(parser, service);

        registerShutdownHook.accept(new Thread(() -> {
            logger.info("Остановка приложения");

            scheduler.close();

            if (webServer != null) {
                webServer.stop();
            }

            factory.close();

            logger.info("Ресурсы освобождены");
        }));

        scheduler.start(interval, TimeUnit.SECONDS);
    }
}