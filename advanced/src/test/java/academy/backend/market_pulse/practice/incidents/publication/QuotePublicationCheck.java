package academy.backend.market_pulse.practice.incidents.publication;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Цена при открытии карточки")
class QuotePublicationCheck {
    @Test
    @DisplayName("До получения цены карточка показывает загрузку, затем показывает 315,50 ₽")
    void showsThePriceWhenItIsReady() throws InterruptedException {
        var card = new QuotePublication();
        var decoding = new CompletableFuture<Void>();
        var price = new CompletableFuture<Integer>();
        Thread worker = Thread.startVirtualThread(() -> card.publish(() -> {
            decoding.complete(null);
            return price.orTimeout(3, SECONDS).join();
        }));

        try {
            decoding.orTimeout(2, SECONDS).join();
            assertEquals(OptionalInt.empty(), card.current());
        } finally {
            price.complete(31_550);
        }
        assertTrue(worker.join(Duration.ofSeconds(2)));
        assertEquals(OptionalInt.of(31_550), card.current());
    }

    @Test
    @DisplayName("Если биржа прислала ноль копеек, на карточке виден ноль")
    void zeroIsARealPrice() {
        var card = new QuotePublication();
        card.publish(() -> 0);
        assertEquals(OptionalInt.of(0), card.current());
    }
}
