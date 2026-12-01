# Тестирование планировщика

В `SyncSchedulerTest` парсер и сервис заменены mock-объектами. Для ожидания выполнения задачи используется CountDownLatch.

| Тест | Сценарий |
| --- | --- |
| `runsTaskPeriodically` | При интервале 50 мс парсер вызывается не менее трёх раз за отведённые 5 секунд |
| `keepsRunningAfterFailure` | После исключения в первом цикле выполняется следующий цикл |
| `synchronizesNonEmptyArticles` | Непустой список передаётся сервису |
| `forcesShutdownWhenExecutorDoesNotTerminate` | При превышении времени ожидания вызывается shutdownNow |
| `preservesInterruptWhenClosingExecutor` | При InterruptedException восстанавливается флаг прерывания потока |

Запуск: `mvn "-Dtest=SyncSchedulerTest" test`. Результат: 5 успешных тестов.
