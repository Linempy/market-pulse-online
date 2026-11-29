package academy.backend.market_pulse.practice.batch;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;

import java.util.concurrent.ThreadLocalRandom;

import static java.util.concurrent.TimeUnit.NANOSECONDS;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Избранное пользователя")
class QuoteBatchLoaderCheck {
    private static final long SEED = Long.getLong("quotes.seed", ThreadLocalRandom.current().nextLong());

    @DisplayName("Все сто бумаг остаются на экране при сбоях поставщиков, а избранное открывается быстрее")
    @RepeatedTest(value = 2, name = "{displayName} (пример {currentRepetition} из {totalRepetitions})")
    void opensAllCardsFaster(RepetitionInfo repetition) {
        long seed = SEED + repetition.getCurrentRepetition() - 1;
        System.out.printf("quotes.seed=%d, сценарий=%d%n", SEED, seed);
        try (var screen = new WatchlistScenario(seed)) {
            var before = screen.openWithV1();
            var after = screen.openWithV2();
            assertEquals(screen.expectedCards(), before.cards());
            assertEquals(screen.expectedCards(), after.cards());
            System.out.printf("100 бумаг: V1 %d мс, V2 %d мс%n",
                    NANOSECONDS.toMillis(before.nanos()), NANOSECONDS.toMillis(after.nanos()));
            assertTrue(after.nanos() <= before.nanos() * 0.8, "Избранное должно открываться хотя бы на 20% быстрее");
        }
    }
}
