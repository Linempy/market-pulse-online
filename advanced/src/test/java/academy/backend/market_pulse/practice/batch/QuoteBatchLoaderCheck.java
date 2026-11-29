package academy.backend.market_pulse.practice.batch;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(value = 8, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class QuoteBatchLoaderCheck {
    private final ExecutorService workers = Executors.newFixedThreadPool(4);

    @AfterEach
    void stopWorkers() {
        workers.shutdownNow();
    }

    @Test
    void independentQuotesLoadInParallelAndKeepTheirPositions() throws Exception {
        var releaseSlowQuote = new CountDownLatch(1);
        var fastFinished = new CountDownLatch(1);
        var loader = new QuoteBatchLoader(workers, 2, ticker -> {
            if (ticker.equals("T")) {
                awaitRelease(releaseSlowQuote);
                return BigDecimal.ONE;
            }
            fastFinished.countDown();
            return BigDecimal.TEN;
        });

        try {
            var result = loader.load(List.of("T", "GAZP"));
            assertTrue(fastFinished.await(2, SECONDS), "GAZP должен загрузиться, пока T ждёт");
            assertFalse(result.isDone(), "Цены T ещё нет");
            releaseSlowQuote.countDown();
            assertEquals(List.of(BigDecimal.ONE, BigDecimal.TEN), result.get(2, SECONDS));
        } finally {
            releaseSlowQuote.countDown();
        }
    }

    @Test
    void twoScreensShareOneProviderQuota() throws Exception {
        var entered = new LinkedBlockingQueue<String>();
        var release = new CountDownLatch(1);
        var active = new AtomicInteger();
        var peak = new AtomicInteger();
        var loader = new QuoteBatchLoader(workers, 2, ticker -> {
            peak.accumulateAndGet(active.incrementAndGet(), Math::max);
            try {
                entered.add(ticker);
                awaitRelease(release);
                return BigDecimal.ONE;
            } finally {
                active.decrementAndGet();
            }
        });

        try {
            var first = loader.load(List.of("T", "GAZP"));
            assertNotNull(entered.poll(2, SECONDS));
            assertNotNull(entered.poll(2, SECONDS));
            var second = loader.load(List.of("AAPL"));
            assertNull(entered.poll(300, MILLISECONDS), "Оба слота поставщика уже заняты");
            release.countDown();
            assertEquals(2, first.get(2, SECONDS).size());
            assertEquals(List.of(BigDecimal.ONE), second.get(2, SECONDS));
            assertEquals(2, peak.get());
        } finally {
            release.countDown();
        }
    }

    @Test
    void failedRequestReleasesItsSlotForTheNextBatch() throws Exception {
        var offline = new IllegalStateException("Нет ответа от поставщика");
        var loader = new QuoteBatchLoader(workers, 1, ticker -> {
            if (ticker.equals("T")) {
                throw offline;
            }
            return BigDecimal.TEN;
        });

        var failed = loader.load(List.of("T"));
        assertSame(offline, assertThrows(ExecutionException.class, () -> failed.get(2, SECONDS)).getCause());
        assertEquals(List.of(BigDecimal.TEN, BigDecimal.TEN),
                loader.load(List.of("AAPL", "AAPL")).get(2, SECONDS));
    }

    @Test
    void emptyScreenDoesNotCallTheProvider() throws Exception {
        var loader = new QuoteBatchLoader(workers, 1, ticker -> fail("Пустой список не требует запроса"));
        assertEquals(List.of(), loader.load(List.of()).get(2, SECONDS));
    }

    private static void awaitRelease(CountDownLatch release) {
        try {
            if (!release.await(4, SECONDS)) {
                throw new AssertionError("Поставщик не дождался продолжения проверки");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }
}
