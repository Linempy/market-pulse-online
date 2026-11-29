package academy.backend.market_pulse.practice.batch.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record Price(BigDecimal amount, Instant timestamp) {}
