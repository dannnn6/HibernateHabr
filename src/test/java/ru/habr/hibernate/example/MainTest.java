package ru.habr.hibernate.example;

import org.h2.tools.Server;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import ru.habr.hibernate.example.parser.JsoupHabrParser;
import ru.habr.hibernate.example.parser.MockHabrParser;
import ru.habr.hibernate.example.scheduler.SyncScheduler;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MainTest {

    @Test
    void startsH2WithMockParserAndClosesResources() throws SQLException {
        // Arrange
        SessionFactory factory = mock(SessionFactory.class);
        Server server = mock(Server.class);
        when(server.start()).thenReturn(server);
        List<Thread> hooks = new ArrayList<>();
        List<Object> arguments = new ArrayList<>();

        try (MockedConstruction<Configuration> configurations = mockConstruction(
                Configuration.class, (configuration, context) -> {
                    when(configuration.configure(anyString())).thenReturn(configuration);
                    when(configuration.buildSessionFactory()).thenReturn(factory);
                });
             MockedConstruction<SyncScheduler> schedulers = mockConstruction(
                SyncScheduler.class, (scheduler, context) -> arguments.addAll(context.arguments()));
             MockedStatic<Server> servers = mockStatic(Server.class)) {

            servers.when(() -> Server.createWebServer("-web", "-webPort", "8082"))
                .thenReturn(server);

            // Act
            Main.start(new String[]{"--h2", "--mock"}, null, hooks::add);

            // Assert
            Configuration configuration = configurations.constructed().getFirst();
            verify(configuration).configure("hibernate-h2.cfg.xml");
            verify(configuration, never()).setProperty(anyString(), anyString());
            assertInstanceOf(MockHabrParser.class, arguments.getFirst());
            SyncScheduler scheduler = schedulers.constructed().getFirst();
            verify(scheduler).start(10, TimeUnit.SECONDS);
            verify(server).start();
            assertEquals(1, hooks.size());

            hooks.getFirst().run();
            var order = inOrder(scheduler, server, factory);
            order.verify(scheduler).close();
            order.verify(server).stop();
            order.verify(factory).close();
        }
    }

    @Test
    void startsPostgreSQLWithRealParserWithoutH2Console() throws SQLException {
        // Arrange
        SessionFactory factory = mock(SessionFactory.class);
        List<Thread> hooks = new ArrayList<>();
        List<Object> arguments = new ArrayList<>();

        try (MockedConstruction<Configuration> configurations = mockConstruction(
                Configuration.class, (configuration, context) -> {
                    when(configuration.configure(anyString())).thenReturn(configuration);
                    when(configuration.buildSessionFactory()).thenReturn(factory);
                });
             MockedConstruction<SyncScheduler> schedulers = mockConstruction(
                SyncScheduler.class, (scheduler, context) -> arguments.addAll(context.arguments()));
             MockedStatic<Server> servers = mockStatic(Server.class)) {

            // Act
            Main.start(new String[0], "test-password", hooks::add);

            // Assert
            Configuration configuration = configurations.constructed().getFirst();
            verify(configuration).configure("hibernate.cfg.xml");
            verify(configuration).setProperty("hibernate.connection.password", "test-password");
            assertInstanceOf(JsoupHabrParser.class, arguments.getFirst());
            SyncScheduler scheduler = schedulers.constructed().getFirst();
            verify(scheduler).start(300, TimeUnit.SECONDS);
            servers.verifyNoInteractions();
            assertEquals(1, hooks.size());

            hooks.getFirst().run();
            var order = inOrder(scheduler, factory);
            order.verify(scheduler).close();
            order.verify(factory).close();
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rejectsMissingPostgreSQLPassword(String password) {
        // Arrange
        try (MockedConstruction<Configuration> configurations = mockConstruction(
                Configuration.class, (configuration, context) ->
                    when(configuration.configure(anyString())).thenReturn(configuration))) {

            // Act
            IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> Main.start(new String[0], password, hook -> fail("Unexpected hook")));

            // Assert
            assertEquals("Не задана переменная HABR_DB_PASSWORD", exception.getMessage());
            verify(configurations.constructed().getFirst(), never()).buildSessionFactory();
        }
    }

    @Test
    void closesFactoryWhenH2ConsoleFails() throws SQLException {
        // Arrange
        SessionFactory factory = mock(SessionFactory.class);
        SQLException failure = new SQLException("Port unavailable");
        try (MockedConstruction<Configuration> configurations = mockConstruction(
                Configuration.class, (configuration, context) -> {
                    when(configuration.configure(anyString())).thenReturn(configuration);
                    when(configuration.buildSessionFactory()).thenReturn(factory);
                });
             MockedStatic<Server> servers = mockStatic(Server.class)) {
            servers.when(() -> Server.createWebServer("-web", "-webPort", "8082"))
                .thenThrow(failure);

            // Act
            SQLException exception = assertThrows(SQLException.class,
                () -> Main.start(new String[]{"--h2"}, null, hook -> fail("Unexpected hook")));

            // Assert
            assertSame(failure, exception);
            verify(factory).close();
        }
    }
}
