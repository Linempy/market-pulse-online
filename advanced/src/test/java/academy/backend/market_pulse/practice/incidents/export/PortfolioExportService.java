package academy.backend.market_pulse.practice.incidents.export;

import academy.backend.market_pulse.dto.portfolio.PortfolioPosition;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

/** Готовит отдельную CSV-выгрузку для каждого портфеля из заявки. */
final class PortfolioExportService {
    @FunctionalInterface
    interface PositionLoader {
        List<PortfolioPosition> load(String portfolioId) throws IOException, InterruptedException;
    }

    record PortfolioCsv(String portfolioId, String contents) {}

    private final ExecutorService workers;
    private final PositionLoader positions;

    PortfolioExportService(ExecutorService workers, PositionLoader positions) {
        this.workers = workers;
        this.positions = positions;
    }

    List<Future<PortfolioCsv>> exportAll(List<String> portfolioIds) {
        return portfolioIds.stream()
                .map(id -> workers.submit(() -> exportPortfolio(id)))
                .toList();
    }

    private PortfolioCsv exportPortfolio(String id) throws IOException, InterruptedException, ExecutionException {
        List<PortfolioPosition> snapshot = positions.load(id);
        Future<String> contents = workers.submit(() -> formatCsv(snapshot));
        return new PortfolioCsv(id, contents.get());
    }

    private static String formatCsv(List<PortfolioPosition> positions) {
        var csv = new StringBuilder("ticker,quantity,currency\n");
        for (var position : positions) {
            String ticker = position.ticker().replace("\"", "\"\"");
            csv.append('"').append(ticker).append("\",")
                    .append(position.quantity().toPlainString()).append(',')
                    .append(position.currency().name()).append('\n');
        }
        return csv.toString();
    }
}
