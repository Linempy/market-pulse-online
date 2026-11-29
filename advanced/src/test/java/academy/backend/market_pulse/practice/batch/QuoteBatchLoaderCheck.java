package academy.backend.market_pulse.practice.batch;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import academy.backend.market_pulse.practice.batch.WatchlistClient.Price;
import academy.backend.market_pulse.practice.batch.WatchlistClient.Unavailable;

import static java.util.concurrent.TimeUnit.NANOSECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(value = 15, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class QuoteBatchLoaderCheck {
    private static final long BASE_SEED = Long.getLong("quotes.seed", ThreadLocalRandom.current().nextLong());
    private final ExecutorService workers = Executors.newFixedThreadPool(8);

    @AfterEach
    void stopWorkers() {
        workers.shutdownNow();
    }

    @RepeatedTest(5)
    void bothUsersReceiveEveryCardDespiteProviderErrors(RepetitionInfo repetition) throws Exception {
        long seed = BASE_SEED + repetition.getCurrentRepetition();
        System.out.printf("quotes.seed=%d, повтор %d, сценарий %d%n", BASE_SEED, repetition.getCurrentRepetition(), seed);
        var client = new MockWatchlistClient(seed);
        var loader = new QuoteBatchLoaderV2(client, workers, 3);
        var first = loader.load("sergey");
        var second = loader.load("anna");
        assertCards(client, "sergey", first.get(5, SECONDS));
        assertCards(client, "anna", second.get(5, SECONDS));
        assertTrue(client.peakPriceRequests() <= 3, "Лимит по ценам общий для обоих пользователей");
    }

    private static void assertCards(MockWatchlistClient client, String userId, List<QuoteCard> cards) {
        assertEquals(client.profiles.get(userId).value().orElseThrow(), cards.stream().map(QuoteCard::ticker).toList());
        for (var card : cards) {
            var script = client.instruments.get(card.ticker());
            assertEquals(script.name().value(), card.name(), card.ticker());
            var received = script.prices().values().stream().flatMap(reply -> reply.value().stream()).toList();
            if (received.isEmpty()) {
                assertTrue(card.prices().isEmpty(), card.ticker());
                continue;
            }
            var stats = card.prices().orElseThrow();
            var ordered = received.stream().map(Price::amount).sorted().toList();
            assertEquals(ordered.size(), stats.sourceCount());
            assertEquals(0, ordered.getFirst().compareTo(stats.min()));
            assertEquals(0, ordered.getLast().compareTo(stats.max()));
            BigDecimal middle = switch (ordered.size()) {
                case 1 -> ordered.getFirst();
                case 2 -> ordered.getFirst().add(ordered.getLast()).divide(BigDecimal.TWO);
                case 3 -> ordered.get(1);
                default -> throw new AssertionError("В сценарии три источника");
            };
            assertEquals(0, middle.compareTo(stats.median()));
            assertTrue(received.contains(stats.latest()));
            for (var price : received) {
                assertFalse(price.timestamp().isAfter(stats.latest().timestamp()));
                if (price.timestamp().equals(stats.latest().timestamp())) {
                    assertTrue(price.amount().compareTo(stats.latest().amount()) <= 0);
                }
            }
        }
    }

    @Test
    void sourcesCanReplyWhileTheInstrumentDirectoryIsStillBusy() throws Exception {
        var threeSources = new CountDownLatch(3);
        var releaseDirectory = new CountDownLatch(1);
        var client = new WatchlistClient() {
            public List<String> getWatchlist(String userId) {
                return List.of("T");
            }

            public String getInstrumentName(String ticker) {
                try {
                    if (!releaseDirectory.await(4, SECONDS)) {
                        throw new AssertionError("Справочник не дождался окончания проверки");
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                return "Т-Технологии";
            }

            public Price getPrice(String ticker, Source source) {
                threeSources.countDown();
                return new Price(BigDecimal.TEN, Instant.EPOCH);
            }
        };
        try {
            var result = new QuoteBatchLoaderV2(client, workers, 3).load("sergey");
            assertTrue(threeSources.await(2, SECONDS), "Запросы цен могут уйти, пока справочник занят");
            assertFalse(result.isDone(), "Для полной карточки ещё нужно дождаться названия");
            releaseDirectory.countDown();
            assertEquals("Т-Технологии", result.get(2, SECONDS).getFirst().name().orElseThrow());
        } finally {
            releaseDirectory.countDown();
        }
    }

    @Test
    void anEmptyWatchlistAndAnUnavailableProfileHaveDifferentResults() throws Exception {
        var client = new MockWatchlistClient(BASE_SEED);
        var v2 = new QuoteBatchLoaderV2(client, workers, 3);
        assertEquals(List.of(), v2.load("new-user").get(5, SECONDS));
        var error = assertThrows(ExecutionException.class, () -> v2.load("offline").get(5, SECONDS));
        assertInstanceOf(Unavailable.class, error.getCause());
    }

    @Test
    void evenMedianKeepsHalfAKopeckAndTimestampTiesAreStable() {
        var time = Instant.parse("2026-01-01T10:00:00Z");
        var lower = new Price(new BigDecimal("100.00"), time);
        var higher = new Price(new BigDecimal("100.01"), time);
        var stats = QuoteCard.summarize(List.of(higher, lower)).orElseThrow();
        assertEquals(0, new BigDecimal("100.005").compareTo(stats.median()));
        assertEquals(higher, stats.latest());
    }

    @Test
    void v2LoadsTheSameCardsFasterThanV1() throws Exception {
        var ratios = new ArrayList<Double>();
        for (int round = 0; round < 3; round++) {
            long seed = BASE_SEED + round;
            var sequentialClient = new MockWatchlistClient(seed);
            var parallelClient = new MockWatchlistClient(seed);
            var v1 = new QuoteBatchLoaderV1(sequentialClient);
            var v2 = new QuoteBatchLoaderV2(parallelClient, workers, 3);
            Callable<List<QuoteCard>> baseline = () -> v1.load("sergey");
            Callable<List<QuoteCard>> candidate = () -> v2.load("sergey").get(5, SECONDS);
            Timed sequential;
            Timed parallel;
            if (round % 2 == 0) {
                sequential = measure(baseline);
                parallel = measure(candidate);
            } else {
                parallel = measure(candidate);
                sequential = measure(baseline);
            }
            assertCards(sequentialClient, "sergey", sequential.cards());
            assertEquals(sequential.cards(), parallel.cards());
            assertTrue(parallelClient.peakPriceRequests() <= 3);
            ratios.add((double) parallel.nanos() / sequential.nanos());
            System.out.printf("seed=%d: V1 %d мс, V2 %d мс%n", seed,
                    NANOSECONDS.toMillis(sequential.nanos()), NANOSECONDS.toMillis(parallel.nanos()));
        }
        ratios.sort(Comparator.naturalOrder());
        assertTrue(ratios.get(1) <= 0.80, "Медианное отношение V2/V1 должно быть ≤ 0,80: " + ratios);
    }

    private record Timed(List<QuoteCard> cards, long nanos) {}

    private static Timed measure(Callable<List<QuoteCard>> load) throws Exception {
        long start = System.nanoTime();
        var cards = load.call();
        return new Timed(cards, System.nanoTime() - start);
    }
}
