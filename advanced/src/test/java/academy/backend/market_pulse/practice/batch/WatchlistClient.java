package academy.backend.market_pulse.practice.batch;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Блокирующие вызовы профиля, справочника бумаг и трёх источников цен в рублях. */
interface WatchlistClient {
    enum Source { EXCHANGE, BROKER, PARTNER }

    record Price(BigDecimal amount, Instant timestamp) {}

    class Unavailable extends RuntimeException {
        Unavailable(String message) {
            super(message);
        }
    }

    List<String> getWatchlist(String userId);
    String getInstrumentName(String ticker);
    Price getPrice(String ticker, Source source);
}
