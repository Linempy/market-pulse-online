package academy.backend.market_pulse.practice.quota;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeoutException;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuoteQuotaCheck {
    @Test
    void thirdRequestWaitsUntilOneOfTwoFinishes() throws Exception {
        var quota = new QuoteQuota(2);
        var bothAtProvider = new CountDownLatch(2);
        var firstReply = new CompletableFuture<Void>();
        var secondReply = new CompletableFuture<Void>();
        var thirdAtProvider = new CountDownLatch(1);
        var callers = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var first = hold(callers, quota, bothAtProvider, firstReply);
            var second = hold(callers, quota, bothAtProvider, secondReply);
            assertTrue(bothAtProvider.await(5, SECONDS), "Поставщик может принять два запроса одновременно");

            var thirdReady = new CountDownLatch(1);
            var third = callers.submit(() -> {
                thirdReady.countDown();
                quota.refresh(thirdAtProvider::countDown);
                return null;
            });
            assertTrue(thirdReady.await(5, SECONDS));
            assertThrows(TimeoutException.class, () -> third.get(200, MILLISECONDS), "Третий клиент ждёт место");
            assertEquals(1, thirdAtProvider.getCount(), "Поставщик уже обрабатывает два запроса");

            firstReply.complete(null);
            first.get(5, SECONDS);
            third.get(5, SECONDS);
            assertEquals(0, thirdAtProvider.getCount(), "Одного свободного места достаточно");
            secondReply.complete(null);
            second.get(5, SECONDS);
        } finally {
            firstReply.complete(null);
            secondReply.complete(null);
            callers.shutdownNow();
        }
    }

    @Test
    void nextClientCanRefreshAfterSupplierFailure() throws Exception {
        var quota = new QuoteQuota(1);
        var offline = new IllegalStateException("Поставщик недоступен");
        var callers = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var failed = callers.submit(() -> {
                quota.refresh(() -> { throw offline; });
                return null;
            });
            var error = assertThrows(ExecutionException.class, () -> failed.get(5, SECONDS));
            assertSame(offline, error.getCause(), "Клиент должен узнать причину отказа");

            var nextAtProvider = new CountDownLatch(1);
            var next = callers.submit(() -> {
                quota.refresh(nextAtProvider::countDown);
                return null;
            });
            next.get(5, SECONDS);
            assertEquals(0, nextAtProvider.getCount(), "После ошибки можно снова запрашивать цену");
        } finally {
            callers.shutdownNow();
        }
    }

    @Test
    void interruptedClientNeverSendsItsRequestOrCreatesAnExtraSlot() throws Exception {
        var quota = new QuoteQuota(1);
        var firstAtProvider = new CountDownLatch(1);
        var firstReply = new CompletableFuture<Void>();
        var unwantedRequest = new CountDownLatch(1);
        var callers = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var first = hold(callers, quota, firstAtProvider, firstReply);
            assertTrue(firstAtProvider.await(5, SECONDS), "Первый запрос занял место");

            var waitingClient = new CompletableFuture<Thread>();
            var waiting = callers.submit(() -> {
                waitingClient.complete(Thread.currentThread());
                quota.refresh(unwantedRequest::countDown);
                return null;
            });
            waitingClient.get(5, SECONDS).interrupt();
            var error = assertThrows(ExecutionException.class, () -> waiting.get(5, SECONDS));
            assertInstanceOf(InterruptedException.class, error.getCause(), "Клиент прекратил ждать");
            assertEquals(1, unwantedRequest.getCount(), "Отменённый запрос не должен дойти до поставщика");

            var nextReady = new CountDownLatch(1);
            var nextAtProvider = new CountDownLatch(1);
            var next = callers.submit(() -> {
                nextReady.countDown();
                quota.refresh(nextAtProvider::countDown);
                return null;
            });
            assertTrue(nextReady.await(5, SECONDS));
            assertThrows(TimeoutException.class, () -> next.get(200, MILLISECONDS), "Первый запрос ещё выполняется");
            assertEquals(1, nextAtProvider.getCount());
            firstReply.complete(null);
            first.get(5, SECONDS);
            next.get(5, SECONDS);
            assertEquals(0, nextAtProvider.getCount(), "Следующий клиент дождался своей очереди");
        } finally {
            firstReply.complete(null);
            callers.shutdownNow();
        }
    }

    private static Future<Void> hold(ExecutorService callers, QuoteQuota quota,
                                     CountDownLatch atProvider, CompletableFuture<Void> reply) {
        return callers.submit(() -> {
            quota.refresh(() -> {
                atProvider.countDown();
                reply.join();
            });
            return null;
        });
    }
}
