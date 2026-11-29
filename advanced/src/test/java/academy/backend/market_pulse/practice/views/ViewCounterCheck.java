package academy.backend.market_pulse.practice.views;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViewCounterCheck {
    @Test
    void countsBothViewsWhenSecondCardFinishesFirst() throws Exception {
        var counter = new ViewCounter();
        var firstScreenStarted = new CompletableFuture<Void>();
        var finishFirstScreen = new CompletableFuture<Void>();

        var workers = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var firstView = workers.submit(() -> counter.openCard(() -> {
                firstScreenStarted.complete(null);
                finishFirstScreen.join();
            }));
            firstScreenStarted.get(5, SECONDS);
            var secondView = workers.submit(() -> counter.openCard(() -> {}));
            secondView.get(5, SECONDS);
            assertEquals(1, counter.total(), "Пока открыт только второй экран");
            finishFirstScreen.complete(null);
            firstView.get(5, SECONDS);
        } finally {
            finishFirstScreen.complete(null);
            workers.shutdownNow();
        }

        assertEquals(2, counter.total(), "Два пользователя увидели карточку");
    }

    @Test
    void countsViewsDuringPeakTraffic() throws Exception {
        var counter = new ViewCounter();
        int users = 12;
        int viewsPerUser = 500;
        var ready = new CountDownLatch(users);
        var start = new CountDownLatch(1);
        var workers = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var visits = new ArrayList<Future<?>>();
            for (int user = 0; user < users; user++) {
                visits.add(workers.submit(() -> {
                    ready.countDown();
                    start.await();
                    for (int i = 0; i < viewsPerUser; i++) {
                        counter.openCard(() -> {});
                    }
                    return null;
                }));
            }
            assertTrue(ready.await(5, SECONDS), "Клиенты готовы открыть карточку");
            start.countDown();
            for (var visit : visits) {
                visit.get(5, SECONDS);
            }
        } finally {
            start.countDown();
            workers.shutdownNow();
        }
        assertEquals(users * viewsPerUser, counter.total(), "Каждый показ должен попасть в статистику");
    }

    @Test
    void failedScreenDoesNotCountAsAView() {
        var counter = new ViewCounter();
        assertThrows(IllegalStateException.class, () -> counter.openCard(() -> {
            throw new IllegalStateException("Не удалось показать карточку");
        }));
        assertEquals(0, counter.total());
    }
}
