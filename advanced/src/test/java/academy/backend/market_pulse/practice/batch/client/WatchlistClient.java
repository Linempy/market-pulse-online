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
    private static final System.Logger LOG = System.getLogger(WatchlistClient.class.getName());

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
        var name = get("/instruments/" + ticker).required("name").asText();
        LOG.log(System.Logger.Level.INFO, "Справочник: {0} ({1})", name, ticker);
        return name;
    }

    public Price getPrice(String ticker, PriceSource source) {
        var data = get("/prices/" + source + "/" + ticker);
        var amount = new BigDecimal(data.required("amount").asText());
        var timestamp = Instant.parse(data.required("timestamp").asText());
        LOG.log(System.Logger.Level.INFO, "{0}: {1} ₽ по бумаге {2}, обновлено {3}",
                source, amount.toPlainString(), ticker, timestamp);
        return new Price(amount, timestamp);
    }

    private JsonNode get(String path) {
        var request = HttpRequest.newBuilder(baseUri.resolve(path)).timeout(Duration.ofSeconds(10)).GET().build();
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != HttpURLConnection.HTTP_OK) {
                LOG.log(System.Logger.Level.WARNING, "Нет данных по {0}: HTTP {1}", path, response.statusCode());
                throw new Unavailable(response.statusCode());
            }
            return json.readTree(response.body());
        } catch (IOException e) {
            LOG.log(System.Logger.Level.WARNING, "Не удалось получить данные по {0}: {1}", path, e.getMessage());
            throw new Unavailable(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOG.log(System.Logger.Level.WARNING, "Запрос по {0} прерван", path);
            throw new IllegalStateException(e);
        }
    }
}
