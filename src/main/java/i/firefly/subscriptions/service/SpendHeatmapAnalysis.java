package i.firefly.subscriptions.service;

import static i.firefly.subscriptions.endpoint.ConsoleDtos.HeatmapCell;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.HeatmapData;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.HeatmapMonthLabel;

import i.firefly.subscriptions.model.Transaction;
import i.firefly.subscriptions.model.TransactionSpec;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.util.StringUtils;

/**
 * 每日支出热力图的纯计算逻辑。
 *
 * <p>只处理已入账交易，不访问扩展客户端。
 *
 * @author firefly
 */
final class SpendHeatmapAnalysis {

    static final int HEATMAP_WEEKS = 53;

    private static final Set<String> SETTLED_STATUSES = Set.of("completed", "refunded", "partially_refunded");

    private SpendHeatmapAnalysis() {}

    /** 生成每日支出热力图。 */
    static HeatmapData dailySpendHeatmap(
            List<Transaction> transactions, String currency, OffsetDateTime now, int weeks) {
        var size = Math.max(1, weeks);
        var zone = ZoneId.systemDefault();
        var today = now.atZoneSameInstant(zone).toLocalDate();
        var start = today.minusDays(today.getDayOfWeek().getValue() - 1L + (size - 1L) * 7);
        var target = StringUtils.hasText(currency) ? normalizeCurrency(currency) : "";
        var byDate = new HashMap<LocalDate, HeatmapAccumulator>();
        if (StringUtils.hasText(target)) {
            for (var transaction : transactions) {
                var spec = transaction.getSpec();
                if (spec == null
                        || !isSettled(spec)
                        || spec.getTransactionTime() == null
                        || !target.equals(normalizeCurrency(spec.getCurrency()))) {
                    continue;
                }
                var amount = transactionAmount(spec);
                if (amount == null) {
                    continue;
                }
                var date = spec.getTransactionTime().atZoneSameInstant(zone).toLocalDate();
                var accumulator = byDate.computeIfAbsent(date, key -> new HeatmapAccumulator());
                accumulator.amount += amount;
                accumulator.transactionCount++;
            }
        }
        var rawCells = new ArrayList<HeatmapCell>();
        var monthLabels = new ArrayList<HeatmapMonthLabel>();
        var lastMonth = -1;
        for (var week = 0; week < size; week++) {
            var firstDay = start.plusWeeks(week);
            if (firstDay.getMonthValue() != lastMonth) {
                lastMonth = firstDay.getMonthValue();
                monthLabels.add(new HeatmapMonthLabel(week, String.valueOf(firstDay.getMonthValue())));
            }
            for (var weekday = 0; weekday < 7; weekday++) {
                var date = firstDay.plusDays(weekday);
                var measured = byDate.get(date);
                rawCells.add(new HeatmapCell(
                        date.toString(),
                        week,
                        weekday,
                        measured == null ? 0 : measured.amount,
                        measured == null ? 0 : measured.transactionCount,
                        0,
                        date.isAfter(today)));
            }
        }
        var maxAmount = rawCells.stream().mapToDouble(HeatmapCell::amount).max().orElse(0);
        var cells = rawCells.stream()
                .map(cell -> new HeatmapCell(
                        cell.date(),
                        cell.week(),
                        cell.weekday(),
                        cell.amount(),
                        cell.transactionCount(),
                        cell.future() || cell.amount() <= 0 || maxAmount == 0
                                ? 0
                                : Math.min(4, Math.max(1, (int) Math.ceil(cell.amount() / maxAmount * 4))),
                        cell.future()))
                .toList();
        return new HeatmapData(cells, monthLabels, maxAmount, size);
    }

    private static String normalizeCurrency(String currency) {
        return StringUtils.hasText(currency) ? currency.trim().toUpperCase(Locale.ROOT) : "CNY";
    }

    private static boolean isSettled(TransactionSpec spec) {
        return SETTLED_STATUSES.contains(spec.getStatus());
    }

    private static Double transactionAmount(TransactionSpec spec) {
        return spec.getActualAmount() != null ? spec.getActualAmount() : spec.getOriginalAmount();
    }

    private static final class HeatmapAccumulator {
        private double amount;
        private int transactionCount;
    }
}
