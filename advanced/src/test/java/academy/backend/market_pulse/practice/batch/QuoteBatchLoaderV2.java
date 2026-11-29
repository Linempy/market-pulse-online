package academy.backend.market_pulse.practice.batch;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

final class QuoteBatchLoaderV2 {
    private final Map<String, List<String>> watchlists;
    private final WatchlistClient client;
    private final Executor executor;

    QuoteBatchLoaderV2(Map<String, List<String>> watchlists, WatchlistClient client, Executor executor) {
        this.watchlists = watchlists;
        this.client = client;
        this.executor = executor;
    }

    CompletableFuture<List<QuoteCard>> load(String userId) {
        return CompletableFuture.supplyAsync(() -> new QuoteBatchLoaderV1(watchlists, client).load(userId), executor);
    }
}
