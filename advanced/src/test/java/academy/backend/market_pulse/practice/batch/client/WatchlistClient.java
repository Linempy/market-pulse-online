package academy.backend.market_pulse.practice.batch.client;

import academy.backend.market_pulse.practice.batch.dto.Price;
import academy.backend.market_pulse.practice.batch.dto.PriceSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class WatchlistClient {
    public static final class Unavailable extends RuntimeException {
        private Unavailable(IOException cause) {
            super("Не удалось прочитать ответ поставщика", cause);
        }

        private Unavailable(int status) {
            super("Поставщик вернул HTTP " + status);
        }
    }

    private final Map<String, List<String>> watchlists;
    private final URI baseUri;
    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper();

    public WatchlistClient(Map<String, List<String>> watchlists, URI baseUri, HttpClient http) {
        this.watchlists = Map.copyOf(watchlists);
        this.baseUri = baseUri;
        this.http = http;
    }

    public List<String> getWatchlist(String userId) {
        return watchlists.getOrDefault(userId, List.of());
    }

    public String getInstrumentName(String ticker) {
        return get("/instruments/" + ticker).required("name").asText();
    }

    public Price getPrice(String ticker, PriceSource source) {
        var data = get("/prices/" + source + "/" + ticker);
        var amount = new BigDecimal(data.required("amount").asText());
        var timestamp = Instant.parse(data.required("timestamp").asText());
        return new Price(amount, timestamp);
    }

    private JsonNode get(String path) {
        var request = HttpRequest.newBuilder(baseUri.resolve(path)).timeout(Duration.ofSeconds(10)).GET().build();
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != HttpURLConnection.HTTP_OK) {
                throw new Unavailable(response.statusCode());
            }
            return json.readTree(response.body());
        } catch (IOException e) {
            throw new Unavailable(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
