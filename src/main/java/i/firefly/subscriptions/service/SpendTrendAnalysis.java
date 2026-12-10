package i.firefly.subscriptions.service;

import static i.firefly.subscriptions.endpoint.ConsoleDtos.CurrencySpend;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.SpendRankEntry;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.SpendSegment;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.SpendTrendPoint;

import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.Transaction;
import i.firefly.subscriptions.model.TransactionSpec;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.springframework.util.StringUtils;

/**
 * 支出汇总、趋势与排行的纯计算逻辑。
 *
 * <p>只处理已入账交易，不访问扩展客户端，便于独立测试与复用。
 *
 * @author firefly
 */
final class SpendTrendAnalysis {

    private static final Set<String> SETTLED_STATUSES = Set.of("completed", "refunded", "partially_refunded");

    private SpendTrendAnalysis() {}

    /** 按币种汇总窗口期内的实付金额、当月金额与月均金额。 */
    static List<CurrencySpend> summarizeSpend(List<Transaction> transactions, OffsetDateTime now, int months) {
        var size = Math.max(1, months);
        var currentMonth = YearMonth.from(now.toLocalDate());
        var window = new LinkedHashSet<YearMonth>();
        for (var offset = size - 1; offset >= 0; offset--) {
            window.add(currentMonth.minusMonths(offset));
        }
        var groups = new LinkedHashMap<String, CurrencySpendAccumulator>();
        for (var transaction : transactions) {
            var spec = transaction.getSpec();
            if (spec == null || !isSettled(spec)) {
                continue;
            }
            var amount = transactionAmount(spec);
            if (amount == null) {
                continue;
            }
            var currency = normalizeCurrency(spec.getCurrency());
            var group = groups.computeIfAbsent(currency, key -> new CurrencySpendAccumulator());
            group.total += amount;
            group.transactionCount++;
            if (spec.getTransactionTime() != null) {
                var month = YearMonth.from(spec.getTransactionTime().toLocalDate());
                if (month.equals(currentMonth)) {
                    group.currentMonth += amount;
                }
                if (window.contains(month)) {
                    group.windowTotal += amount;
                }
            }
        }
        return groups.entrySet().stream()
                .map(entry -> new CurrencySpend(
                        entry.getKey(),
                        entry.getValue().total,
                        entry.getValue().currentMonth,
                        entry.getValue().windowTotal / size,
                        entry.getValue().transactionCount))
                .sorted(Comparator.comparingDouble((CurrencySpend item) -> Math.abs(item.total()))
                        .reversed()
                        .thenComparing(CurrencySpend::currency))
                .toList();
    }

    /** 选择统计币种，未指定时取支出金额最大的币种。 */
    static String resolveActiveCurrency(String requested, List<CurrencySpend> spends) {
        var normalized = StringUtils.hasText(requested) ? normalizeCurrency(requested) : "";
        if (StringUtils.hasText(normalized)) {
            return normalized;
        }
        return spends.isEmpty() ? "" : spends.get(0).currency();
    }

    /** 按月份与拆分维度生成支出趋势。 */
    static List<SpendTrendPoint> spendTrend(
            List<Transaction> transactions,
            String currency,
            String dimension,
            int months,
            OffsetDateTime now,
            Map<String, SubscriptionInfo> subscriptionInfo,
            Map<String, String> providerNames,
            Map<String, String> categoryNames) {
        var size = Math.max(1, months);
        var currentMonth = YearMonth.from(now.toLocalDate());
        var keys = new ArrayList<YearMonth>();
        for (var offset = size - 1; offset >= 0; offset--) {
            keys.add(currentMonth.minusMonths(offset));
        }
        if (!StringUtils.hasText(currency)) {
            return keys.stream()
                    .map(month -> new SpendTrendPoint(month.toString(), monthLabel(month), 0, 0, List.of()))
                    .toList();
        }
        var target = normalizeCurrency(currency);
        var allowed = new LinkedHashSet<>(keys);
        var buckets = new HashMap<YearMonth, Map<String, SpendSegmentAccumulator>>();
        for (var transaction : transactions) {
            var spec = transaction.getSpec();
            if (spec == null || !isSettled(spec) || spec.getTransactionTime() == null) {
                continue;
            }
            var amount = transactionAmount(spec);
            if (amount == null || !target.equals(normalizeCurrency(spec.getCurrency()))) {
                continue;
            }
            var month = YearMonth.from(spec.getTransactionTime().toLocalDate());
            if (!allowed.contains(month)) {
                continue;
            }
            var dimensionValue = dimensionOf(spec, dimension, subscriptionInfo, providerNames, categoryNames);
            var bucket = buckets.computeIfAbsent(month, key -> new LinkedHashMap<>());
            var segment = bucket.computeIfAbsent(
                    dimensionValue.key(), key -> new SpendSegmentAccumulator(key, dimensionValue.label()));
            segment.amount += amount;
            segment.transactionCount++;
        }
        return keys.stream()
                .map(month -> {
                    var bucket = buckets.getOrDefault(month, Map.of());
                    var segments = bucket.values().stream()
                            .map(item -> new SpendSegment(item.key, item.label, item.amount, item.transactionCount))
                            .sorted(Comparator.comparingDouble(SpendSegment::amount)
                                    .reversed())
                            .toList();
                    var total =
                            segments.stream().mapToDouble(SpendSegment::amount).sum();
                    var count = segments.stream()
                            .mapToInt(SpendSegment::transactionCount)
                            .sum();
                    return new SpendTrendPoint(month.toString(), monthLabel(month), total, count, segments);
                })
                .toList();
    }

    /** 将趋势中的维度分组聚合为支出排行。 */
    static List<SpendRankEntry> rankSpend(List<SpendTrendPoint> points, int topN) {
        var size = Math.max(1, topN);
        var merged = new LinkedHashMap<String, SpendRankAccumulator>();
        for (var point : points) {
            for (var segment : point.segments()) {
                var entry =
                        merged.computeIfAbsent(segment.key(), key -> new SpendRankAccumulator(key, segment.label()));
                entry.amount += segment.amount();
                entry.transactionCount += segment.transactionCount();
            }
        }
        var sorted = merged.values().stream()
                .sorted(Comparator.comparingDouble((SpendRankAccumulator item) -> item.amount)
                        .reversed())
                .toList();
        var total =
                sorted.stream().mapToDouble(item -> Math.max(0, item.amount)).sum();
        var result = new ArrayList<SpendRankEntry>();
        for (var index = 0; index < Math.min(size, sorted.size()); index++) {
            var item = sorted.get(index);
            result.add(new SpendRankEntry(
                    item.key, item.label, item.amount, item.transactionCount, shareOf(item.amount, total), false));
        }
        if (sorted.size() > size) {
            var rest = sorted.subList(size, sorted.size());
            var amount = rest.stream().mapToDouble(item -> item.amount).sum();
            var count = rest.stream().mapToInt(item -> item.transactionCount).sum();
            result.add(new SpendRankEntry(
                    "__other__", "其他 (" + rest.size() + ")", amount, count, shareOf(amount, total), true));
        }
        return result;
    }

    /** 构建订阅到名称、供应商与分类的映射，供支出维度聚合使用。 */
    static Map<String, SubscriptionInfo> buildSubscriptionInfo(
            List<Subscription> subscriptions, List<EntitlementPeriod> periods, List<Plan> plans) {
        var availablePlans = plans.stream()
                .filter(plan -> plan.getMetadata() != null && plan.getSpec() != null)
                .toList();
        var categoryByPlan = toStringMap(
                availablePlans,
                plan -> plan.getMetadata().getName(),
                plan -> plan.getSpec().getCategoryId());
        var planNames = toStringMap(
                availablePlans,
                plan -> plan.getMetadata().getName(),
                plan -> plan.getSpec().getName());
        var latestPlan = new HashMap<String, String>();
        periods.stream()
                .filter(period -> period.getSpec() != null)
                .sorted(Comparator.comparing(
                        (EntitlementPeriod period) -> period.getSpec().getStartDate(),
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .forEach(period -> {
                    var subscriptionId = period.getSpec().getSubscriptionId();
                    if (StringUtils.hasText(subscriptionId) && !latestPlan.containsKey(subscriptionId)) {
                        latestPlan.put(subscriptionId, period.getSpec().getPlanId());
                    }
                });
        var result = new HashMap<String, SubscriptionInfo>();
        for (var subscription : subscriptions) {
            if (subscription.getMetadata() == null || subscription.getSpec() == null) {
                continue;
            }
            var name = subscription.getMetadata().getName();
            var planId = latestPlan.getOrDefault(name, subscription.getSpec().getPlanId());
            var resolvedPlanId = StringUtils.hasText(planId) ? planId : null;
            result.put(
                    name,
                    new SubscriptionInfo(
                            resolvedPlanId != null ? planNames.getOrDefault(planId, planId) : name,
                            resolvedPlanId,
                            subscription.getSpec().getProviderId(),
                            subscription.getSpec().getProvider(),
                            resolvedPlanId != null ? categoryByPlan.get(planId) : null));
        }
        return result;
    }

    /** 归一化支出拆分维度，非法值回退为供应商。 */
    static String normalizeDimension(String dimension) {
        if ("category".equals(dimension) || "plan".equals(dimension)) {
            return dimension;
        }
        return "provider";
    }

    /** 归一化币种，缺省为人民币。 */
    static String normalizeCurrency(String currency) {
        return StringUtils.hasText(currency) ? currency.trim().toUpperCase(Locale.ROOT) : "CNY";
    }

    /** 构建忽略空值的名称映射，避免 Collectors.toMap 在值为 null 时抛 NPE。 */
    static <T> Map<String, String> toStringMap(List<T> items, Function<T, String> keyFn, Function<T, String> valueFn) {
        var result = new HashMap<String, String>();
        for (var item : items) {
            var key = keyFn.apply(item);
            var value = valueFn.apply(item);
            if (StringUtils.hasText(key) && value != null) {
                result.putIfAbsent(key, value);
            }
        }
        return result;
    }

    private static Dimension dimensionOf(
            TransactionSpec spec,
            String dimension,
            Map<String, SubscriptionInfo> subscriptionInfo,
            Map<String, String> providerNames,
            Map<String, String> categoryNames) {
        var linked =
                StringUtils.hasText(spec.getSubscriptionId()) ? subscriptionInfo.get(spec.getSubscriptionId()) : null;
        if ("provider".equals(dimension)) {
            var providerId = StringUtils.hasText(spec.getProviderId())
                    ? spec.getProviderId()
                    : linked == null ? null : linked.providerId();
            var legacy = linked == null ? null : linked.legacyProvider();
            var key = StringUtils.hasText(providerId) ? providerId : StringUtils.hasText(legacy) ? legacy : "__unset__";
            var label = StringUtils.hasText(providerId)
                    ? providerNames.getOrDefault(providerId, providerId)
                    : StringUtils.hasText(legacy) ? legacy : "未设置";
            return new Dimension(key, label);
        }
        if ("category".equals(dimension)) {
            var categoryId = linked == null ? null : linked.categoryId();
            var key = StringUtils.hasText(categoryId) ? categoryId : "__uncategorized__";
            var label = StringUtils.hasText(categoryId) ? categoryNames.getOrDefault(categoryId, categoryId) : "未分类";
            return new Dimension(key, label);
        }
        var planId = linked == null ? null : linked.planId();
        var key = StringUtils.hasText(planId) ? planId : "__unset__";
        var label = StringUtils.hasText(planId)
                ? linked != null && StringUtils.hasText(linked.name()) ? linked.name() : planId
                : "未关联套餐";
        return new Dimension(key, label);
    }

    private static double shareOf(double amount, double total) {
        return total > 0 ? Math.max(0, amount) / total : 0;
    }

    private static String monthLabel(YearMonth month) {
        return month.getMonthValue() + "月";
    }

    private static boolean isSettled(TransactionSpec spec) {
        return SETTLED_STATUSES.contains(spec.getStatus());
    }

    private static Double transactionAmount(TransactionSpec spec) {
        return spec.getActualAmount() != null ? spec.getActualAmount() : spec.getOriginalAmount();
    }

    record SubscriptionInfo(String name, String planId, String providerId, String legacyProvider, String categoryId) {}

    private record Dimension(String key, String label) {}

    private static final class CurrencySpendAccumulator {
        private double total;
        private double currentMonth;
        private double windowTotal;
        private int transactionCount;
    }

    private static final class SpendSegmentAccumulator {
        private final String key;
        private final String label;
        private double amount;
        private int transactionCount;

        private SpendSegmentAccumulator(String key, String label) {
            this.key = key;
            this.label = label;
        }
    }

    private static final class SpendRankAccumulator {
        private final String key;
        private final String label;
        private double amount;
        private int transactionCount;

        private SpendRankAccumulator(String key, String label) {
            this.key = key;
            this.label = label;
        }
    }
}
