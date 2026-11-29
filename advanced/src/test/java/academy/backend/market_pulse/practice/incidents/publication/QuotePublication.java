package academy.backend.market_pulse.practice.incidents.publication;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.function.Supplier;

final class QuotePublication {
    private BigDecimal priceRubles = BigDecimal.ZERO;
    private volatile boolean priceReceived;

    void publish(Supplier<BigDecimal> decodePrice) {
        priceReceived = true;
        priceRubles = decodePrice.get();
    }

    Optional<BigDecimal> currentPriceRubles() {
        return priceReceived ? Optional.of(priceRubles) : Optional.empty();
    }
}
