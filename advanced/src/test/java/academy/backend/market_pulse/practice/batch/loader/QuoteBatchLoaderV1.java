package academy.backend.market_pulse.practice.batch.loader;

import academy.backend.market_pulse.practice.batch.client.WatchlistClient;
import academy.backend.market_pulse.practice.batch.dto.Price;
import academy.backend.market_pulse.practice.batch.dto.PriceSource;
import academy.backend.market_pulse.practice.batch.dto.QuoteCard;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public final class QuoteBatchLoaderV1 implements QuoteBatchLoader {
    @Override
    public CompletableFuture<List<QuoteCard>> load(String userId, WatchlistClient client) {
        var cards = new ArrayList<QuoteCard>();
        for (String ticker : client.getWatchlist(userId)) {
            cards.add(loadCard(ticker, client));
        }
        return CompletableFuture.completedFuture(List.copyOf(cards));
    }

    private QuoteCard loadCard(String ticker, WatchlistClient client) {
        var name = requestIfAvailable(() -> client.getInstrumentName(ticker));
        var prices = new ArrayList<Price>();
        for (PriceSource source : PriceSource.values()) {
            requestIfAvailable(() -> client.getPrice(ticker, source)).ifPresent(prices::add);
        }
        return new QuoteCard(ticker, name, QuoteCard.summarize(prices));
    }

    private <T> Optional<T> requestIfAvailable(Supplier<T> request) {
        try {
            return Optional.of(request.get());
        } catch (WatchlistClient.Unavailable unavailable) {
            return Optional.empty();
        }
    }
}
