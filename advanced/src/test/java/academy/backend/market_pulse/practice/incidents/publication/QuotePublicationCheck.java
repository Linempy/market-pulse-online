package academy.backend.market_pulse.practice.incidents.publication;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;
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
        var expectedPrice = new BigDecimal("315.50");
        var decodingStarted = new CompletableFuture<Void>();
        var decodedPrice = new CompletableFuture<BigDecimal>();
        Thread publisher = Thread.startVirtualThread(() -> card.publish(() -> {
            decodingStarted.complete(null);
            return decodedPrice.orTimeout(3, SECONDS).join();
        }));

        try {
            decodingStarted.orTimeout(2, SECONDS).join();
            assertEquals(Optional.empty(), card.currentPriceRubles());
        } finally {
            decodedPrice.complete(expectedPrice);
            assertTrue(publisher.join(Duration.ofSeconds(2)));
        }

        assertEquals(Optional.of(expectedPrice), card.currentPriceRubles());
    }

    @Test
    @DisplayName("Если биржа прислала ноль рублей, на карточке виден ноль")
    void zeroIsARealPrice() {
        var card = new QuotePublication();
        var zeroRubles = new BigDecimal("0.00");
        card.publish(() -> zeroRubles);
        assertEquals(Optional.of(zeroRubles), card.currentPriceRubles());
    }
}
