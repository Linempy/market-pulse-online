package academy.backend.market_pulse.practice.incidents.publication;

import java.util.OptionalInt;
import java.util.function.IntSupplier;

/** Один экземпляр на открытие карточки. Сетевой поток публикует первую полученную цену. */
final class QuotePublication {
    private int priceInKopecks;
    private volatile boolean ready;

    void publish(IntSupplier decodePrice) {
        ready = true;
        priceInKopecks = decodePrice.getAsInt();
    }

    OptionalInt current() {
        return ready ? OptionalInt.of(priceInKopecks) : OptionalInt.empty();
    }
}
