package academy.backend.market_pulse.practice.incidents.subscription;

final class QuoteSubscription {
    @FunctionalInterface
    interface Feed {
        void listen() throws InterruptedException;
    }

    private final Thread reader;
    private boolean closed;

    private QuoteSubscription(Feed feed) {
        reader = Thread.ofPlatform().name("quote-feed").unstarted(() -> {
            try {
                feed.listen();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } finally {
                markClosed();
            }
        });
    }

    static QuoteSubscription start(Feed feed) {
        var subscription = new QuoteSubscription(feed);
        subscription.reader.start();
        return subscription;
    }

    synchronized void close() throws InterruptedException {
        reader.interrupt();
        reader.join();
    }

    private synchronized void markClosed() {
        closed = true;
    }

    synchronized boolean isClosed() {
        return closed;
    }
}
