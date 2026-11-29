package academy.backend.market_pulse.practice.incidents.export;

import academy.backend.market_pulse.dto.portfolio.PortfolioPosition;
import academy.backend.market_pulse.practice.incidents.export.PortfolioExportService.PortfolioCsv;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeoutException;

import static academy.backend.market_pulse.model.Currency.RUB;
import static academy.backend.market_pulse.model.Currency.USD;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class PortfolioExportCheck {
    private static final List<String> REQUEST = List.of("BROKER", "IIS");
    private static final Map<String, List<PortfolioPosition>> POSITIONS = Map.of(
            "BROKER", List.of(new PortfolioPosition("T", new BigDecimal("3.5"), RUB),
                    new PortfolioPosition("AAPL", new BigDecimal("2"), USD)),
            "IIS", List.of(new PortfolioPosition("GAZP", new BigDecimal("10"), RUB)));

    @Test
    void returnsRequestedPortfoliosWithTheirPositionsInOrder() throws Exception {
        var workers = exportPool(3);
        try {
            var service = new PortfolioExportService(workers, POSITIONS::get);
            assertExports(service.exportAll(REQUEST));
        } finally {
            stop(workers);
        }
    }

    @Test
    void completesTheBatchWhenBothPortfoliosFinishLoadingTogether() throws Exception {
        var positionsLoaded = new CountDownLatch(REQUEST.size());
        var workers = exportPool(2);
        try {
            var service = new PortfolioExportService(workers, id -> {
                var snapshot = POSITIONS.get(id);
                positionsLoaded.countDown();
                if (!positionsLoaded.await(5, SECONDS)) {
                    throw new IllegalStateException("Вторая загрузка позиций не началась");
                }
                return snapshot;
            });
            var files = service.exportAll(REQUEST);
            assertTrue(positionsLoaded.await(5, SECONDS), "Источник должен получить запрос по каждому портфелю");
            assertExports(files);
        } finally {
            stop(workers);
        }
    }

    private static void assertExports(List<Future<PortfolioCsv>> files) throws Exception {
        assertEquals(REQUEST.size(), files.size());
        try {
            assertEquals(new PortfolioCsv("BROKER", """
                    ticker,quantity,currency
                    "T",3.5,RUB
                    "AAPL",2,USD
                    """), files.getFirst().get(2, SECONDS));
            assertEquals(new PortfolioCsv("IIS", """
                    ticker,quantity,currency
                    "GAZP",10,RUB
                    """), files.getLast().get(2, SECONDS));
        } catch (TimeoutException timeout) {
            fail("Позиции загружены, но клиент не дождался CSV за две секунды", timeout);
        }
    }

    private static ExecutorService exportPool(int workers) {
        return Executors.newFixedThreadPool(workers, Thread.ofPlatform().name("portfolio-export-", 1).factory());
    }

    private static void stop(ExecutorService workers) throws InterruptedException {
        workers.shutdownNow();
        assertTrue(workers.awaitTermination(5, SECONDS), "Потоки экспорта должны завершиться после проверки");
    }
}
