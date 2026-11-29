package academy.backend.market_pulse.practice.batch.dto;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public record QuoteCard(String ticker, Optional<String> name, Optional<PriceStats> prices) {
    public record PriceStats(BigDecimal min, BigDecimal max, Price latest, BigDecimal median, int sourceCount) {}

    public static Optional<PriceStats> summarize(List<Price> observations) {
        if (observations.isEmpty()) {
            return Optional.empty();
        }
        var amounts = observations.stream().map(Price::amount).sorted().toList();
        int size = amounts.size();
        var median = amounts.get((size - 1) / 2).add(amounts.get(size / 2)).divide(BigDecimal.TWO);
        var latest = observations.stream()
                .max(Comparator.comparing(Price::timestamp).thenComparing(Price::amount))
                .orElseThrow();
        return Optional.of(new PriceStats(amounts.getFirst(), amounts.getLast(), latest, median, size));
    }
}
