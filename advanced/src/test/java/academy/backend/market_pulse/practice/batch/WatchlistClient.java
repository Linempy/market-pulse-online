package academy.backend.market_pulse.practice.batch;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

final class WatchlistClient {
    enum Source { EXCHANGE, BROKER, PARTNER }

    record Price(BigDecimal amount, Instant timestamp) {}

    static final class Unavailable extends RuntimeException {
        Unavailable(IOException cause) {
            super("Не удалось прочитать ответ поставщика", cause);
        }

        Unavailable(int status) {
            super("Поставщик вернул HTTP " + status);
        }
    }

    private final URI baseUri;
    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper();

    WatchlistClient(URI baseUri, HttpClient http) {
        this.baseUri = baseUri;
        this.http = http;
    }

    String getInstrumentName(String ticker) {
        return get("/instruments/" + ticker).required("name").asText();
    }

    Price getPrice(String ticker, Source source) {
        var data = get("/prices/" + source + "/" + ticker);
        return new Price(new BigDecimal(data.required("amount").asText()), Instant.parse(data.required("timestamp").asText()));
    }

    private JsonNode get(String path) {
        var request = HttpRequest.newBuilder(baseUri.resolve(path)).timeout(Duration.ofSeconds(10)).GET().build();
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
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
