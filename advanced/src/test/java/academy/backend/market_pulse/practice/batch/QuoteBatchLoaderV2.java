package academy.backend.market_pulse.practice.batch;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

final class QuoteBatchLoaderV2 {
    private final WatchlistClient client;
    private final Executor executor;
    private final int priceLimit;

    QuoteBatchLoaderV2(WatchlistClient client, Executor executor, int priceLimit) {
        if (priceLimit < 1) {
            throw new IllegalArgumentException("Лимит запросов цен должен быть положительным");
        }
        this.client = client;
        this.executor = executor;
        this.priceLimit = priceLimit;
    }

    CompletableFuture<List<QuoteCard>> load(String userId) {
        // TODO: постройте пайплайн вместо последовательного обхода.
        // priceLimit общий для всех одновременных загрузок этого экземпляра.
        return CompletableFuture.supplyAsync(() -> new QuoteBatchLoaderV1(client).load(userId), executor);
    }
}
