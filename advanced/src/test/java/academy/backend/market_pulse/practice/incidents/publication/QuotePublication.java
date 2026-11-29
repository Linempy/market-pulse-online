package academy.backend.market_pulse.practice.incidents.publication;

import java.util.OptionalInt;
import java.util.function.IntSupplier;

final class QuotePublication {
    private int kopecks;
    private volatile boolean priceReceived;

    void publish(IntSupplier decodePrice) {
        priceReceived = true;
        kopecks = decodePrice.getAsInt();
    }

    OptionalInt currentPriceInKopecks() {
        return priceReceived ? OptionalInt.of(kopecks) : OptionalInt.empty();
    }
}
