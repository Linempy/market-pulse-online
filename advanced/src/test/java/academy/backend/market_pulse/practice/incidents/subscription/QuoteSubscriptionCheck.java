package academy.backend.market_pulse.practice.incidents.subscription;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

class QuoteSubscriptionCheck {
    @Test
    void closingTheCardWaitsForTheFeedToDisconnectAndReturns() throws Exception {
        var connected = new CountDownLatch(1);
        var disconnecting = new CountDownLatch(1);
        var allowDisconnect = new CountDownLatch(1);
        var subscription = QuoteSubscription.start(() -> {
            connected.countDown();
            try {
                new CountDownLatch(1).await();
            } catch (InterruptedException stop) {
                disconnecting.countDown();
                if (!allowDisconnect.await(5, SECONDS)) {
                    throw new AssertionError("Тест не разрешил закрыть соединение");
                }
            }
        });
        var ui = Executors.newSingleThreadExecutor();
        try {
            assertTrue(connected.await(2, SECONDS));
            var close = ui.submit(() -> {
                subscription.close();
                return null;
            });
            assertTrue(disconnecting.await(2, SECONDS), "Закрытие должно разбудить читателя");
            assertThrows(TimeoutException.class, () -> close.get(100, MILLISECONDS), "Соединение ещё закрывается");
            allowDisconnect.countDown();
            close.get(2, SECONDS);
            assertTrue(subscription.isClosed(), "Перед возвратом из close подписка должна закрыться");
        } finally {
            allowDisconnect.countDown();
            // Прерывание выводит зависший вызов close из join и освобождает тестовые потоки.
            ui.shutdownNow();
            assertTrue(ui.awaitTermination(2, SECONDS));
        }
    }

    @Test
    void closingAnAlreadyFinishedSubscriptionIsSafe() throws Exception {
        var disconnected = new CountDownLatch(1);
        var subscription = QuoteSubscription.start(disconnected::countDown);
        assertTrue(disconnected.await(2, SECONDS));
        // Дожидаемся конца обычного чтения до повторного закрытия.
        long deadline = System.nanoTime() + SECONDS.toNanos(2);
        while (!subscription.isClosed() && System.nanoTime() < deadline) {
            Thread.onSpinWait();
        }
        assertTrue(subscription.isClosed());
        subscription.close();
        subscription.close();
    }
}
