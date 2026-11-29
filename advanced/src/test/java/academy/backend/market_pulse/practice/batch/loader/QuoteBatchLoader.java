package academy.backend.market_pulse.practice.batch.loader;

import academy.backend.market_pulse.practice.batch.client.WatchlistClient;
import academy.backend.market_pulse.practice.batch.dto.QuoteCard;

import java.util.List;
import java.util.concurrent.CompletableFuture;

@FunctionalInterface
public interface QuoteBatchLoader {
    CompletableFuture<List<QuoteCard>> load(String userId, WatchlistClient client);
}
