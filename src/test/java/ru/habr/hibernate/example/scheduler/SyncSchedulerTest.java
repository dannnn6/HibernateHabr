package ru.habr.hibernate.example.scheduler;

import org.junit.jupiter.api.Test;
import ru.habr.hibernate.example.parser.HabrParser;
import ru.habr.hibernate.example.service.HabrSyncService;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ScheduledExecutorService;
import ru.habr.hibernate.example.parser.MockHabrParser;
import ru.habr.hibernate.example.dto.ParsedPublicationDto;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class SyncSchedulerTest {
    @Test
    void runsTaskPeriodically() throws InterruptedException {
        HabrParser parser = mock(HabrParser.class);
        HabrSyncService service = mock(HabrSyncService.class);

        CountDownLatch latch = new CountDownLatch(3);

        when(parser.parseArticles()).thenAnswer(invocation -> {
            latch.countDown();
            return List.of();
        });

        try (SyncScheduler scheduler = new SyncScheduler(parser, service)) {
            scheduler.start(50, TimeUnit.MILLISECONDS);

            assertTrue(latch.await(5, TimeUnit.SECONDS));
        }

        verify(parser, atLeast(3)).parseArticles();
    }

    @Test
    void keepsRunningAfterFailure() throws InterruptedException {
        HabrParser parser = mock(HabrParser.class);
        HabrSyncService service = mock(HabrSyncService.class);

        CountDownLatch latch = new CountDownLatch(1);

        when(parser.parseArticles())
            .thenThrow(new IllegalStateException("Ошибка парсера"))
            .thenAnswer(invocation -> {
                latch.countDown();
                return List.of();
            });

        try (SyncScheduler scheduler = new SyncScheduler(parser, service)) {
            scheduler.start(50, TimeUnit.MILLISECONDS);

            assertTrue(latch.await(5, TimeUnit.SECONDS));
        }

        verify(parser, atLeast(2)).parseArticles();
    }

    @Test
    void synchronizesNonEmptyArticles() throws InterruptedException {
        // Arrange
        HabrParser parser = mock(HabrParser.class);
        HabrSyncService service = mock(HabrSyncService.class);
        List<ParsedPublicationDto> articles = new MockHabrParser().parseArticles();
        CountDownLatch latch = new CountDownLatch(1);
        when(parser.parseArticles()).thenReturn(articles);
        when(service.saveOrUpdateArticles(articles)).thenAnswer(invocation -> {
            latch.countDown();
            return articles.size();
        });

        // Act
        try (SyncScheduler scheduler = new SyncScheduler(parser, service)) {
            scheduler.start(1, TimeUnit.DAYS);
            assertTrue(latch.await(5, TimeUnit.SECONDS));
        }

        // Assert
        verify(service).saveOrUpdateArticles(articles);
    }

    @Test
    void forcesShutdownWhenExecutorDoesNotTerminate() throws InterruptedException {
        // Arrange
        ScheduledExecutorService executor = mock(ScheduledExecutorService.class);
        when(executor.awaitTermination(10, TimeUnit.SECONDS)).thenReturn(false);
        SyncScheduler scheduler = new SyncScheduler(mock(HabrParser.class),
            mock(HabrSyncService.class), executor);

        // Act
        scheduler.close();

        // Assert
        var order = inOrder(executor);
        order.verify(executor).shutdown();
        order.verify(executor).awaitTermination(10, TimeUnit.SECONDS);
        order.verify(executor).shutdownNow();
    }

    @Test
    void preservesInterruptWhenClosingExecutor() throws InterruptedException {
        // Arrange
        ScheduledExecutorService executor = mock(ScheduledExecutorService.class);
        when(executor.awaitTermination(10, TimeUnit.SECONDS)).thenThrow(new InterruptedException());
        SyncScheduler scheduler = new SyncScheduler(mock(HabrParser.class),
            mock(HabrSyncService.class), executor);

        try {
            // Act
            scheduler.close();

            // Assert
            assertTrue(Thread.currentThread().isInterrupted());
            verify(executor).shutdownNow();
        } finally {
            Thread.interrupted();
        }
    }
}
