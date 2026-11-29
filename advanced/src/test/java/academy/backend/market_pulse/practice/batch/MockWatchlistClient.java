package academy.backend.market_pulse.practice.batch;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

/** Сценарий разыгрывается при создании клиента. Ответ конкретного источника не зависит от порядка вызовов. */
final class MockWatchlistClient implements WatchlistClient {
    record Reply<T>(int delayMs, Optional<T> value) {
        T receive() {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Вызов прерван", ex);
            }
            return value.orElseThrow(() -> new Unavailable("Сервис временно недоступен"));
        }
    }

    record Instrument(Reply<String> name, Map<Source, Reply<Price>> prices) {}

    final Map<String, Reply<List<String>>> profiles;
    final Map<String, Instrument> instruments;
    private final AtomicInteger activePrices = new AtomicInteger();
    private final AtomicInteger peakPrices = new AtomicInteger();

    MockWatchlistClient(long seed) {
        var random = new Random(seed);
        var tickers = new ArrayList<>(List.of("T", "GAZP", "SBER", "OZON", "YDEX", "MOEX"));
        Collections.shuffle(tickers, random);
        var scripts = new HashMap<String, Instrument>();
        for (int i = 0; i < tickers.size(); i++) {
            var ticker = tickers.get(i);
            // В каждом прогоне есть полный ответ, две цены, одна цена, только имя и полный отказ.
            int priceCount = switch (i) {
                case 0 -> 3;
                case 1 -> 2;
                case 2 -> 1;
                case 3, 4 -> 0;
                default -> random.nextInt(4);
            };
            var sources = new ArrayList<>(List.of(Source.values()));
            Collections.shuffle(sources, random);
            var prices = new EnumMap<Source, Reply<Price>>(Source.class);
            for (int j = 0; j < sources.size(); j++) {
                var amount = BigDecimal.valueOf(random.nextInt(10_000, 50_000), 2);
                var timestamp = Instant.ofEpochSecond(1_800_000_000L + random.nextInt(120));
                Optional<Price> value = j < priceCount ? Optional.of(new Price(amount, timestamp)) : Optional.empty();
                prices.put(sources.get(j), reply(random, value));
            }
            boolean hasName = i != 2 && i != 4;
            var name = reply(random, hasName ? Optional.of("Компания " + ticker) : Optional.empty());
            scripts.put(ticker, new Instrument(name, Map.copyOf(prices)));
        }
        instruments = Map.copyOf(scripts);
        profiles = Map.of(
                "sergey", reply(random, Optional.of(List.copyOf(tickers))),
                "anna", reply(random, Optional.of(List.copyOf(tickers.subList(0, 3).reversed()))),
                "new-user", reply(random, Optional.of(List.of())),
                "offline", reply(random, Optional.empty()));
    }

    private static <T> Reply<T> reply(Random random, Optional<T> value) {
        return new Reply<>(random.nextInt(8, 21), value);
    }

    public List<String> getWatchlist(String userId) {
        return profiles.get(userId).receive();
    }

    public String getInstrumentName(String ticker) {
        return instruments.get(ticker).name().receive();
    }

    public Price getPrice(String ticker, Source source) {
        peakPrices.accumulateAndGet(activePrices.incrementAndGet(), Math::max);
        try {
            return instruments.get(ticker).prices().get(source).receive();
        } finally {
            activePrices.decrementAndGet();
        }
    }

    int peakPriceRequests() {
        return peakPrices.get();
    }
}
