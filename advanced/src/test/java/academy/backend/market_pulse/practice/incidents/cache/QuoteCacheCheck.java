package academy.backend.market_pulse.practice.incidents.cache;

import academy.backend.market_pulse.practice.incidents.cache.QuoteCache.Quote;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class QuoteCacheCheck {
    private final Map<String, CompletableFuture<Quote>> nextResponses = new HashMap<>();
    private final QuoteCache cache = new QuoteCache(nextResponses::remove);

    @Test
    void delayedResponseDoesNotRollBackTheCard() throws Exception {
        var delayedResponse = new CompletableFuture<Quote>();
        var automaticRefresh = startRefresh("T", delayedResponse);
        assertEquals(Optional.empty(), cache.current("T"));

        var latest = quote("T", 48, "310.40");
        receive(latest);
        assertEquals(Optional.of(latest), cache.current("T"));

        delayedResponse.complete(quote("T", 47, "311.80"));
        automaticRefresh.get(3, SECONDS);
        assertEquals(Optional.of(latest), cache.current("T"),
                "Карточка уже показала ревизию 48");
    }

    @Test
    void earlierRequestCanBringTheNewestRevision() throws Exception {
        var delayedResponse = new CompletableFuture<Quote>();
        var automaticRefresh = startRefresh("T", delayedResponse);
        receive(quote("T", 48, "310.40"));

        var latest = quote("T", 49, "309.70");
        delayedResponse.complete(latest);
        automaticRefresh.get(3, SECONDS);
        assertEquals(Optional.of(latest), cache.current("T"));
    }

    @Test
    void eachTickerFollowsItsOwnRevisions() throws Exception {
        receive(quote("T", 47, "311.80"));
        var gazp = quote("GAZP", 3, "120.50");
        receive(gazp);
        var latestT = quote("T", 48, "310.40");
        receive(latestT);

        assertEquals(Optional.of(latestT), cache.current("T"));
        assertEquals(Optional.of(gazp), cache.current("GAZP"));
    }

    @Test
    void failedRefreshLeavesTheLastQuoteAvailable() throws Exception {
        var known = quote("T", 48, "310.40");
        receive(known);
        var offline = new IOException("Поставщик закрыл соединение");
        var failed = startRefresh("T", CompletableFuture.failedFuture(offline));

        var problem = assertThrows(ExecutionException.class, () -> failed.get(3, SECONDS));
        assertSame(offline, problem.getCause());
        assertEquals(Optional.of(known), cache.current("T"));
    }

    private CompletableFuture<Void> startRefresh(String ticker, CompletableFuture<Quote> response) {
        nextResponses.put(ticker, response);
        return cache.refresh(ticker);
    }

    private void receive(Quote quote) throws Exception {
        startRefresh(quote.ticker(), CompletableFuture.completedFuture(quote)).get(3, SECONDS);
    }

    private static Quote quote(String ticker, long revision, String price) {
        return new Quote(ticker, revision, new BigDecimal(price));
    }
}
