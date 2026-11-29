package academy.backend.market_pulse.practice.incidents.publication;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.OptionalInt;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(value = 8, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class QuotePublicationCheck {
    @Test
    void cardStaysEmptyUntilTheNetworkThreadHasDecodedThePrice() throws Exception {
        var card = new QuotePublication();
        var decoding = new CountDownLatch(1);
        var finish = new CountDownLatch(1);
        try (var network = Executors.newSingleThreadExecutor()) {
            var update = network.submit(() -> card.publish(() -> {
                decoding.countDown();
                try {
                    if (!finish.await(3, SECONDS)) {
                        throw new AssertionError("Чтение карточки задержало разбор ответа");
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                return 31_550;
            }));
            try {
                assertTrue(decoding.await(2, SECONDS));
                assertEquals(OptionalInt.empty(), card.current(), "Ответ пришёл, но цена ещё не прочитана");
            } finally {
                finish.countDown();
            }
            update.get(2, SECONDS);
            assertEquals(OptionalInt.of(31_550), card.current());
        }
    }

    @Test
    void zeroIsAValidPublishedPrice() {
        var card = new QuotePublication();
        assertEquals(OptionalInt.empty(), card.current());
        card.publish(() -> 0);
        assertEquals(OptionalInt.of(0), card.current());
    }

    @Test
    void malformedResponseLeavesTheCardWaiting() {
        var card = new QuotePublication();
        var error = new IllegalArgumentException("В ответе нет цены");
        assertSame(error, assertThrows(IllegalArgumentException.class, () -> card.publish(() -> {
            throw error;
        })));
        assertEquals(OptionalInt.empty(), card.current());
    }
}
