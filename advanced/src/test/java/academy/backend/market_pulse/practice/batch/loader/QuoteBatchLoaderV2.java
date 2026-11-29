package academy.backend.market_pulse.practice.batch.loader;

import academy.backend.market_pulse.practice.batch.client.WatchlistClient;
import academy.backend.market_pulse.practice.batch.dto.QuoteCard;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class QuoteBatchLoaderV2 implements QuoteBatchLoader {
    @Override
    public CompletableFuture<List<QuoteCard>> load(String userId, WatchlistClient client) {
        throw new UnsupportedOperationException("Реализуйте загрузку избранного");
    }
}
