package academy.backend.market_pulse.practice.batch.scenario;

import academy.backend.market_pulse.practice.batch.client.WatchlistClient;
import academy.backend.market_pulse.practice.batch.dto.QuoteCard;
import academy.backend.market_pulse.practice.batch.loader.QuoteBatchLoader;
import com.github.tomakehurst.wiremock.WireMockServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

public final class WatchlistScenario {
    private static final String USER_ID = "sergey";
    private static final Duration LOAD_TIMEOUT = Duration.ofMinutes(4);
    private final QuoteBatchLoader loader;

    public WatchlistScenario(QuoteBatchLoader loader) {
        this.loader = loader;
    }

    public record Result(List<QuoteCard> expected, List<QuoteCard> actual, Duration elapsed) {}

    public Result run(int quoteCount, long seed) throws InterruptedException, ExecutionException, TimeoutException {
        if (quoteCount < 1) {
            throw new IllegalArgumentException("Для замера quotes.count должно быть больше нуля");
        }
        var server = new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort());
        server.start();
        try (var http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            var expected = new MarketDataStubs(server, seed).registerWatchlist(quoteCount);
            var tickers = expected.stream().map(QuoteCard::ticker).toList();
            var client = new WatchlistClient(Map.of(USER_ID, tickers), URI.create(server.baseUrl()), http);

            long start = System.nanoTime();
            var actual = loader.load(USER_ID, client).get(LOAD_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            return new Result(expected, actual, Duration.ofNanos(System.nanoTime() - start));
        } finally {
            server.stop();
        }
    }
}
