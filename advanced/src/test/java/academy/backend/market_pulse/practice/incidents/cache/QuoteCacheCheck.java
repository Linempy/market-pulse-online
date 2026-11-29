package academy.backend.market_pulse.practice.incidents.cache;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Обновление цены на экране")
class QuoteCacheCheck {
    @Test
    @DisplayName("После обновления страницы старая цена не возвращается на карточку")
    void refreshKeepsTheLatestQuote() {
        var latest = new QuoteCache.Quote("T", 48, new BigDecimal("310.40"));
        var older = new QuoteCache.Quote("T", 47, new BigDecimal("311.80"));
        var timerReply = new CompletableFuture<QuoteCache.Quote>();
        var replies = List.of(timerReply, CompletableFuture.completedFuture(latest)).iterator();
        var cache = new QuoteCache(ticker -> replies.next());

        var automaticRefresh = cache.refresh("T");
        var manualRefresh = cache.refresh("T");
        manualRefresh.join();
        assertEquals(Optional.of(latest), cache.current("T"));

        timerReply.complete(older);
        automaticRefresh.join();
        assertEquals(Optional.of(latest), cache.current("T"));
    }
}
