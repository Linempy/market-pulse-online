package academy.backend.market_pulse.practice.batch.loader;

import academy.backend.market_pulse.practice.batch.client.WatchlistClient;
import academy.backend.market_pulse.practice.batch.dto.Price;
import academy.backend.market_pulse.practice.batch.dto.PriceSource;
import academy.backend.market_pulse.practice.batch.dto.QuoteCard;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;


public final class QuoteBatchLoaderV2 implements QuoteBatchLoader {
    private static final System.Logger LOG = System.getLogger(QuoteBatchLoaderV2.class.getName());
    private static final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    @Override
    public CompletableFuture<List<QuoteCard>> load(String userId, WatchlistClient client) {

        var tickers = client.getWatchlist(userId);
        LOG.log(System.Logger.Level.INFO, "Загружаем избранное пользователя {0}. Бумаг: {1}", userId, tickers.size());
        List<CompletableFuture<QuoteCard>> tasks = new ArrayList<>(tickers.size());
        for (String ticker : tickers) {
            CompletableFuture<QuoteCard> cardFuture = CompletableFuture
                    .supplyAsync(() -> loadCard(ticker, client), executor);
            tasks.add(cardFuture);
        }

        return CompletableFuture.allOf(tasks.toArray(new CompletableFuture<?>[0]))
                .thenApply(_ -> {
                    var cards = tasks.stream()
                                .map(CompletableFuture::join)
                                .toList();
                        LOG.log(System.Logger.Level.INFO, "Избранное загружено. Карточек: {0}", tasks.size());
                    return cards;
                }
                );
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
