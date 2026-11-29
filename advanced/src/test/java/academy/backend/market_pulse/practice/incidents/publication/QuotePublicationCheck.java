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
        var decodingStarted = new CompletableFuture<Void>();
        var decodedKopecks = new CompletableFuture<Integer>();
        Thread publisher = Thread.startVirtualThread(() -> card.publish(() -> {
            decodingStarted.complete(null);
            return decodedKopecks.orTimeout(3, SECONDS).join();
        }));

        try {
            decodingStarted.orTimeout(2, SECONDS).join();
            assertEquals(OptionalInt.empty(), card.currentPriceInKopecks());
        } finally {
            decodedKopecks.complete(31_550);
            assertTrue(publisher.join(Duration.ofSeconds(2)));
        }

        assertEquals(OptionalInt.of(31_550), card.currentPriceInKopecks());
    }

    @Test
    @DisplayName("Если биржа прислала ноль копеек, на карточке виден ноль")
    void zeroIsARealPrice() {
        var card = new QuotePublication();
        card.publish(() -> 0);
        assertEquals(OptionalInt.of(0), card.currentPriceInKopecks());
    }
}
