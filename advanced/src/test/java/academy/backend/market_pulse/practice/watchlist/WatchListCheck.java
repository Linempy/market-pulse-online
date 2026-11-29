package academy.backend.market_pulse.practice.watchlist;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;

class WatchListCheck {
    @Test
    void editsDuringRefreshApplyOnTheNextRefresh() throws Exception {
        var watchList = new WatchList();
        watchList.subscribe("T");
        watchList.subscribe("GAZP");
        watchList.subscribe("T");
        var currentRefresh = watchList.startRefresh();

        assertEquals("T", currentRefresh.next());
        var ui = Executors.newVirtualThreadPerTaskExecutor();
        try {
            ui.submit(() -> {
                watchList.unsubscribe("GAZP");
                watchList.subscribe("LKOH");
            }).get(5, SECONDS);
        } finally {
            ui.shutdownNow();
        }

        assertEquals(List.of("GAZP"), remainingTickers(currentRefresh),
                "Текущий обход должен дочитать подписки, с которыми начинался");
        assertEquals(List.of("T", "LKOH"), remainingTickers(watchList.startRefresh()));
    }

    @Test
    void subscriptionsFromTwoDevicesAreBothSaved() throws Exception {
        var watchList = new WatchList();
        var start = new CountDownLatch(1);
        var clients = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var mobile = clients.submit(() -> {
                start.await();
                for (int i = 0; i < 250; i++) {
                    watchList.subscribe("M" + i);
                }
                return null;
            });
            var desktop = clients.submit(() -> {
                start.await();
                for (int i = 0; i < 250; i++) {
                    watchList.subscribe("D" + i);
                }
                return null;
            });
            start.countDown();
            mobile.get(5, SECONDS);
            desktop.get(5, SECONDS);
        } finally {
            start.countDown();
            clients.shutdownNow();
        }
        var expected = new HashSet<String>();
        for (int i = 0; i < 250; i++) {
            expected.add("M" + i);
            expected.add("D" + i);
        }
        var saved = remainingTickers(watchList.startRefresh());
        assertEquals(expected.size(), saved.size(), "Сохранились все подписки с обоих устройств");
        assertEquals(expected, new HashSet<>(saved));
    }

    private static List<String> remainingTickers(Iterator<String> refresh) {
        var tickers = new ArrayList<String>();
        refresh.forEachRemaining(tickers::add);
        return tickers;
    }
}
