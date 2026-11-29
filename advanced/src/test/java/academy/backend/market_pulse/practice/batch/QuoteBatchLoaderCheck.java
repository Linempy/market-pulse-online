package academy.backend.market_pulse.practice.batch;

import academy.backend.market_pulse.practice.batch.loader.QuoteBatchLoaderV1;
import academy.backend.market_pulse.practice.batch.loader.QuoteBatchLoaderV2;
import academy.backend.market_pulse.practice.batch.scenario.WatchlistScenario;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;

import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Избранное пользователя")
class QuoteBatchLoaderCheck {
    private static final int DEFAULT_QUOTE_COUNT = 100;
    private static final long SEED = Long.getLong("quotes.seed", ThreadLocalRandom.current().nextLong());
    private static final double MAX_TIME_RATIO = 0.8;

    @DisplayName("Пользователь получает информацию обо всех котировках быстрее")
    @RepeatedTest(value = 2, name = "{displayName} (запуск {currentRepetition} из {totalRepetitions})")
    void loadsAllQuotesFaster(RepetitionInfo repetition) throws Exception {
        long seed = SEED + repetition.getCurrentRepetition() - 1;
        int quoteCount = Integer.parseInt(System.getProperty("quotes.count", String.valueOf(DEFAULT_QUOTE_COUNT)));

        var before = new WatchlistScenario(new QuoteBatchLoaderV1()).run(quoteCount, seed);
        assertEquals(quoteCount, before.actual().size());
        assertEquals(before.expected(), before.actual());
        System.out.printf("V1: %d мс%n", before.elapsed().toMillis());

        var after = new WatchlistScenario(new QuoteBatchLoaderV2()).run(quoteCount, seed);
        assertEquals(before.expected(), after.expected());
        assertEquals(after.expected(), after.actual());
        System.out.printf("V2: %d мс. Выигрыш: %d мс%n",
                after.elapsed().toMillis(), before.elapsed().minus(after.elapsed()).toMillis());
        assertTrue(after.elapsed().toNanos() <= before.elapsed().toNanos() * MAX_TIME_RATIO,
                "Избранное должно открываться хотя бы на 20% быстрее");
    }
}
