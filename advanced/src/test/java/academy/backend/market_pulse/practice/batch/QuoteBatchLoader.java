package academy.backend.market_pulse.practice.batch;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;

/** Загружает цены для списка бумаг. Один экземпляр обслуживает несколько экранов. */
final class QuoteBatchLoader {
    QuoteBatchLoader(Executor executor, int limit, Function<String, BigDecimal> fetchPrice) {
        // TODO: подготовьте общее состояние загрузчика. limit всегда положителен.
    }

    CompletableFuture<List<BigDecimal>> load(List<String> tickers) {
        throw new UnsupportedOperationException("Реализуйте загрузку котировок");
    }
}
