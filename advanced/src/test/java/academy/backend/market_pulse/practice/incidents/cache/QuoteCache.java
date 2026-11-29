package academy.backend.market_pulse.practice.incidents.cache;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** Котировки открытых карточек. Таймер и кнопка «Обновить» используют один кэш. */
final class QuoteCache {
    record Quote(String ticker, long revision, BigDecimal price) {}

    @FunctionalInterface
    interface QuoteFeed {
        CompletableFuture<Quote> fetch(String ticker);
    }

    private final QuoteFeed feed;
    private final Map<String, Quote> quotes = new ConcurrentHashMap<>();

    QuoteCache(QuoteFeed feed) {
        this.feed = feed;
    }

    CompletableFuture<Void> refresh(String ticker) {
        return feed.fetch(ticker).thenAccept(quote -> quotes.put(quote.ticker(), quote));
    }

    Optional<Quote> current(String ticker) {
        return Optional.ofNullable(quotes.get(ticker));
    }
}
