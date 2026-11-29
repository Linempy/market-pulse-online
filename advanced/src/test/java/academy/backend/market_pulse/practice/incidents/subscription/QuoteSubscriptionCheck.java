package academy.backend.market_pulse.practice.incidents.subscription;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Отписка от котировок")
class QuoteSubscriptionCheck {
    @Test
    @DisplayName("Клиент получает подтверждение отписки, когда трансляция закончилась")
    void disconnectsAnOpenFeed() throws Exception {
        var feed = new LiveFeed();
        var subscription = QuoteSubscription.start(feed);
        try (var ui = Executors.newVirtualThreadPerTaskExecutor()) {
            var closed = ui.submit(() -> {
                subscription.close();
                return subscription.isClosed();
            });
            try {
                assertTrue(feed.awaitDisconnectRequest());
                assertThrows(TimeoutException.class, () -> closed.get(100, MILLISECONDS));
                feed.finishDisconnect();
                assertTrue(closed.get(2, SECONDS));
            } finally {
                feed.finishDisconnect();
                closed.cancel(true);
            }
        }
    }

    private static final class LiveFeed implements QuoteSubscription.Feed {
        private final CountDownLatch nextQuote = new CountDownLatch(1);
        private final CountDownLatch disconnecting = new CountDownLatch(1);
        private final CompletableFuture<Void> disconnected = new CompletableFuture<>();

        private boolean awaitDisconnectRequest() throws InterruptedException {
            return disconnecting.await(2, SECONDS);
        }

        private void finishDisconnect() {
            disconnected.complete(null);
        }

        @Override
        public void listen() throws InterruptedException {
            try {
                nextQuote.await();
            } finally {
                disconnecting.countDown();
                disconnected.orTimeout(4, SECONDS).join();
            }
        }
    }
}
