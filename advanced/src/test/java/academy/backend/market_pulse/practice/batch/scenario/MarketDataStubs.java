package academy.backend.market_pulse.practice.batch.scenario;

import academy.backend.market_pulse.practice.batch.dto.Price;
import academy.backend.market_pulse.practice.batch.dto.PriceSource;
import academy.backend.market_pulse.practice.batch.dto.QuoteCard;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.tomakehurst.wiremock.WireMockServer;

import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static com.github.tomakehurst.wiremock.client.WireMock.*;

final class MarketDataStubs {
    private static final int MIN_PRICE_KOPECKS = 10_000;
    private static final int MAX_PRICE_KOPECKS_EXCLUSIVE = 50_000;
    private static final int NAME_FAILURE_PERCENT = 20;
    private static final int PRICE_FAILURE_PERCENT = 25;
    private static final int SLOW_RESPONSE_PERCENT = 5;
    private static final int NORMAL_DELAY_MS = 100;
    private static final int MAX_DELAY_MS = 1_000;
    private static final Instant SESSION_START = Instant.parse("2026-11-27T07:00:00Z");

    private final WireMockServer server;
    private final Random random;

    MarketDataStubs(WireMockServer server, long seed) {
        this.server = server;
        this.random = new Random(seed);
    }

    List<QuoteCard> registerWatchlist(int quoteCount) {
        var tickers = new ArrayList<String>();
        for (int number = 1; number <= quoteCount; number++) {
            tickers.add("MP" + number);
        }
        Collections.shuffle(tickers, random);

        var cards = new ArrayList<QuoteCard>();
        cards.add(registerInstrument(tickers.getFirst(), 0, 0));
        if (tickers.size() > 1) {
            cards.add(registerInstrument(tickers.get(1), 100, 100));
            for (String ticker : tickers.subList(2, tickers.size())) {
                cards.add(registerInstrument(ticker, NAME_FAILURE_PERCENT, PRICE_FAILURE_PERCENT));
            }
        }
        return List.copyOf(cards);
    }

    private QuoteCard registerInstrument(String ticker, int nameFailurePercent, int priceFailurePercent) {
        String name = "Компания " + ticker;
        boolean hasName = registerResponse("/instruments/" + ticker, instrumentBody(name), nameFailurePercent);
        var prices = new ArrayList<Price>();
        for (PriceSource source : PriceSource.values()) {
            Price price = nextPrice();
            if (registerResponse("/prices/" + source + "/" + ticker, priceBody(price), priceFailurePercent)) {
                prices.add(price);
            }
        }
        return new QuoteCard(ticker, hasName ? Optional.of(name) : Optional.empty(), QuoteCard.summarize(prices));
    }

    private Price nextPrice() {
        int kopecks = random.nextInt(MIN_PRICE_KOPECKS, MAX_PRICE_KOPECKS_EXCLUSIVE);
        var timestamp = SESSION_START.plusSeconds(random.nextLong(Duration.ofHours(1).toSeconds()));
        return new Price(BigDecimal.valueOf(kopecks, 2), timestamp);
    }

    private boolean registerResponse(String path, ObjectNode body, int failurePercent) {
        boolean available = random.nextInt(100) >= failurePercent;
        var response = available ? okJson(body.toString()) : aResponse().withStatus(unavailableStatus());
        server.stubFor(get(urlEqualTo(path)).willReturn(response.withFixedDelay(responseDelayMs())));
        return available;
    }

    private int unavailableStatus() {
        return random.nextBoolean() ? HttpURLConnection.HTTP_UNAVAILABLE : HttpURLConnection.HTTP_GATEWAY_TIMEOUT;
    }

    private int responseDelayMs() {
        return random.nextInt(100) < SLOW_RESPONSE_PERCENT
                ? random.nextInt(NORMAL_DELAY_MS + 1, MAX_DELAY_MS + 1)
                : NORMAL_DELAY_MS;
    }

    private static ObjectNode instrumentBody(String name) {
        return JsonNodeFactory.instance.objectNode().put("name", name);
    }

    private static ObjectNode priceBody(Price price) {
        return JsonNodeFactory.instance.objectNode()
                .put("amount", price.amount().toPlainString())
                .put("timestamp", price.timestamp().toString());
    }
}
