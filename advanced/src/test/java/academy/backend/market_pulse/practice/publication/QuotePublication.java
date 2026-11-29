package academy.backend.market_pulse.practice.publication;

import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;

final class QuotePublication {
    private int priceInKopecks;

    CompletableFuture<Void> publishWhenReady(CompletableFuture<Integer> response) {
        return response.thenAccept(price -> priceInKopecks = price);
    }

    OptionalInt current() {
        return OptionalInt.of(priceInKopecks);
    }
}
