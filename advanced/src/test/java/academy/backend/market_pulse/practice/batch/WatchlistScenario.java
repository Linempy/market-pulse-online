package academy.backend.market_pulse.practice.batch;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

final class WatchlistScenario implements AutoCloseable {
    private final WireMockServer server = new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort());
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final ExecutorService workers = Executors.newFixedThreadPool(12);
    private final List<QuoteCard> expected = new ArrayList<>();
    private final QuoteBatchLoaderV1 v1;
    private final QuoteBatchLoaderV2 v2;

    WatchlistScenario(long seed) {
        server.start();
        try {
            var random = new Random(seed);
            var tickers = new ArrayList<>(IntStream.rangeClosed(1, 100).mapToObj(i -> "MP" + i).toList());
            Collections.shuffle(tickers, random);
            for (int i = 0; i < tickers.size(); i++) {
                expected.add(setUpInstrument(tickers.get(i), i, random));
            }
            var database = Map.of("sergey", List.copyOf(tickers));
            var client = new WatchlistClient(URI.create(server.baseUrl()), http);
            v1 = new QuoteBatchLoaderV1(database, client);
            v2 = new QuoteBatchLoaderV2(database, client, workers);
        } catch (RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    private QuoteCard setUpInstrument(String ticker, int index, Random random) {
        String name = "Компания " + ticker;
        boolean hasName = index == 0 || (index != 1 && random.nextInt(5) != 0);
        stub("/instruments/" + ticker, "{\"name\":\"" + name + "\"}", hasName, random);
        var observations = new ArrayList<WatchlistClient.Price>();
        for (var source : WatchlistClient.Source.values()) {
            var amount = BigDecimal.valueOf(random.nextInt(10_000, 50_000), 2);
            var time = Instant.parse("2026-11-27T07:00:00Z").plusSeconds(random.nextInt(3600));
            boolean hasPrice = index == 0 || (index > 1 && random.nextInt(4) != 0);
            String body = "{\"amount\":\"" + amount + "\",\"timestamp\":\"" + time + "\"}";
            stub("/prices/" + source + "/" + ticker, body, hasPrice, random);
            if (hasPrice) {
                observations.add(new WatchlistClient.Price(amount, time));
            }
        }
        return new QuoteCard(ticker, hasName ? Optional.of(name) : Optional.empty(), QuoteCard.summarize(observations));
    }

    private void stub(String path, String body, boolean success, Random random) {
        ResponseDefinitionBuilder response = success ? okJson(body) : aResponse().withStatus(random.nextBoolean() ? 503 : 504);
        int delayMs = random.nextInt(20) == 0 ? random.nextInt(101, 1001) : 100;
        server.stubFor(get(urlEqualTo(path)).willReturn(response.withFixedDelay(delayMs)));
    }

    List<QuoteCard> expectedCards() {
        return List.copyOf(expected);
    }

    TimedScreen openWithV1() {
        return measure(() -> v1.load("sergey"));
    }

    TimedScreen openWithV2() {
        return measure(() -> v2.load("sergey").orTimeout(4, TimeUnit.MINUTES).join());
    }

    record TimedScreen(List<QuoteCard> cards, long nanos) {}

    private TimedScreen measure(Supplier<List<QuoteCard>> open) {
        long start = System.nanoTime();
        var cards = open.get();
        return new TimedScreen(cards, System.nanoTime() - start);
    }

    public void close() {
        workers.shutdownNow();
        http.close();
        server.stop();
    }
}
