package ru.habr.hibernate.example.scheduler;

import org.junit.jupiter.api.Test;
import ru.habr.hibernate.example.parser.HabrParser;
import ru.habr.hibernate.example.service.HabrSyncService;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
}
