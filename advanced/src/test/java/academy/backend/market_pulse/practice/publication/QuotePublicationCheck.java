package academy.backend.market_pulse.practice.publication;

import org.junit.jupiter.api.Test;

import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuotePublicationCheck {
    @Test
    void cardCanShowLoadingWhileSupplierIsBusy() throws Exception {
        var quote = new QuotePublication();
        var response = new CompletableFuture<Integer>();
        var clients = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var publication = clients.submit(() -> quote.publishWhenReady(response)).get(5, SECONDS);
            assertFalse(publication.isDone(), "Поставщик ещё не ответил");
            assertEquals(OptionalInt.empty(), clients.submit(quote::current).get(5, SECONDS),
                    "Пока цена загружается, карточка должна оставаться пустой");
            response.complete(31_550);
            publication.get(5, SECONDS);
            assertEquals(OptionalInt.of(31_550), quote.current());
        } finally {
            response.complete(31_550);
            clients.shutdownNow();
        }
    }

    @Test
    void aRealZeroPriceCountsAsAnAnswer() throws Exception {
        var quote = new QuotePublication();
        quote.publishWhenReady(CompletableFuture.completedFuture(0)).get(5, SECONDS);
        assertEquals(OptionalInt.of(0), quote.current(), "Поставщик прислал нулевую цену");
    }

    @Test
    void failedResponseLeavesThePriceUnpublished() {
        var quote = new QuotePublication();
        var offline = new IllegalStateException("Нет связи с поставщиком");
        var publication = quote.publishWhenReady(CompletableFuture.failedFuture(offline));

        var error = assertThrows(ExecutionException.class, () -> publication.get(5, SECONDS));
        assertSame(offline, error.getCause());
        assertEquals(OptionalInt.empty(), quote.current(), "По этому запросу цены не будет");
    }

    @Test
    void theUiReadsThePriceWithoutJoiningThePublication() throws Exception {
        var quote = new QuotePublication();
        var response = new CompletableFuture<Integer>();
        var uiStarted = new CountDownLatch(1);
        var clients = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var publication = clients.submit(() -> quote.publishWhenReady(response)).get(5, SECONDS);
            var displayed = clients.submit(() -> {
                uiStarted.countDown();
                while (true) {
                    var price = quote.current();
                    if (price.isPresent()) {
                        return price.getAsInt();
                    }
                    Thread.sleep(1);
                }
            });
            assertTrue(uiStarted.await(5, SECONDS), "Карточка открыта");
            response.complete(31_550);
            assertEquals(31_550, displayed.get(5, SECONDS));
            publication.get(5, SECONDS);
        } finally {
            response.complete(31_550);
            clients.shutdownNow();
        }
    }
}
