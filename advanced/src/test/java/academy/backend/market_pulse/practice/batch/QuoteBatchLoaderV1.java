package academy.backend.market_pulse.practice.batch;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import academy.backend.market_pulse.practice.batch.WatchlistClient.Price;
import academy.backend.market_pulse.practice.batch.WatchlistClient.Source;
import academy.backend.market_pulse.practice.batch.WatchlistClient.Unavailable;

/** Последовательная версия, с которой сравниваем экран после доработки. */
final class QuoteBatchLoaderV1 {
    private final WatchlistClient client;

    QuoteBatchLoaderV1(WatchlistClient client) {
        this.client = client;
    }

    List<QuoteCard> load(String userId) {
        var cards = new ArrayList<QuoteCard>();
        for (String ticker : client.getWatchlist(userId)) {
            var name = available(() -> client.getInstrumentName(ticker));
            var prices = new ArrayList<Price>();
            for (Source source : Source.values()) {
                available(() -> client.getPrice(ticker, source)).ifPresent(prices::add);
            }
            cards.add(new QuoteCard(ticker, name, QuoteCard.summarize(prices)));
        }
        return List.copyOf(cards);
    }

    static <T> Optional<T> available(Supplier<T> request) {
        try {
            return Optional.of(request.get());
        } catch (Unavailable ex) {
            return Optional.empty();
        }
    }
}
