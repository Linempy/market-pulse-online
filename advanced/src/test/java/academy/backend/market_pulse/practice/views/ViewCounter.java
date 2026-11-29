package academy.backend.market_pulse.practice.views;

final class ViewCounter {
    private int views;

    void openCard(Runnable render) {
        int viewsAfterOpen = views + 1;
        render.run();
        views = viewsAfterOpen;
    }

    int total() {
        return views;
    }
}
