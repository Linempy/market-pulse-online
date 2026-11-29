package academy.backend.market_pulse.practice.quota;

final class QuoteQuota {
    private final int limit;
    private int activeRequests;

    QuoteQuota(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("Лимит запросов должен быть положительным");
        }
        this.limit = limit;
    }

    void refresh(Runnable request) throws InterruptedException {
        if (activeRequests >= limit) {
            throw new IllegalStateException("Лимит запросов исчерпан");
        }
        activeRequests++;
        request.run();
        activeRequests--;
    }
}
