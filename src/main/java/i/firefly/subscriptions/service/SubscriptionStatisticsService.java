package i.firefly.subscriptions.service;

import static i.firefly.subscriptions.ConsoleDtos.Statistics;
import static i.firefly.subscriptions.ConsoleDtos.SubscriptionSummary;

import i.firefly.subscriptions.Category;
import i.firefly.subscriptions.EntitlementPeriod;
import i.firefly.subscriptions.Plan;
import i.firefly.subscriptions.Provider;
import i.firefly.subscriptions.Subscription;
import i.firefly.subscriptions.Transaction;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.Extension;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * 控制台统计页与订阅详情汇总的聚合查询服务。
 *
 * <p>负责加载统计所需的资源，再将计算委托给 {@link SpendAnalysis} 与 {@link UpcomingAnalysis}。
 *
 * @author firefly
 */
@Component
public class SubscriptionStatisticsService {

    static final int DEFAULT_STATISTICS_MONTHS = 12;

    private final ReactiveExtensionClient client;

    public SubscriptionStatisticsService(ReactiveExtensionClient client) {
        this.client = client;
    }

    /**
     * 查询订阅详情页侧栏需要的汇总指标。
     *
     * @param name 订阅资源名称
     * @return 汇总指标
     */
    public Mono<SubscriptionSummary> getSubscriptionSummary(String name) {
        return Mono.zip(
                        periodsBySubscription(name).collectList(),
                        transactionsBySubscription(name).collectList())
                .map(tuple -> {
                    var periods = tuple.getT1();
                    var transactions = tuple.getT2();
                    var now = OffsetDateTime.now();
                    var upcoming = UpcomingAnalysis.upcomingItems(periods, UpcomingAnalysis.UPCOMING_DAYS, now);
                    var spendGroups = SpendTrendAnalysis.summarizeSpend(transactions, now, DEFAULT_STATISTICS_MONTHS);
                    var renewalCount = (int) upcoming.stream()
                            .filter(item -> "renewal".equals(item.kind()))
                            .count();
                    var expiryCount = (int) upcoming.stream()
                            .filter(item -> "expiry".equals(item.kind()))
                            .count();
                    return new SubscriptionSummary(
                            UpcomingAnalysis.countActivePeriods(periods, now),
                            periods.size(),
                            upcoming.size(),
                            renewalCount,
                            expiryCount,
                            transactions.size(),
                            spendGroups);
                });
    }

    /**
     * 统计页聚合查询。
     *
     * @param months 统计窗口月数
     * @param currency 当前币种，为空时自动选择金额最大的币种
     * @param dimension 支出拆分维度：provider、category 或 plan
     * @return 统计结果
     */
    public Mono<Statistics> getStatistics(int months, String currency, String dimension) {
        var normalizedMonths = Math.max(1, Math.min(months, 60));
        var normalizedDimension = SpendTrendAnalysis.normalizeDimension(dimension);
        return Mono.zip(
                        listActive(Subscription.class).collectList(),
                        listActive(EntitlementPeriod.class).collectList(),
                        listActive(Transaction.class).collectList(),
                        listActive(Plan.class).collectList(),
                        listActive(Provider.class).collectList(),
                        listActive(Category.class).collectList())
                .map(tuple -> buildStatistics(
                        tuple.getT1(),
                        tuple.getT2(),
                        tuple.getT3(),
                        tuple.getT4(),
                        tuple.getT5(),
                        tuple.getT6(),
                        normalizedMonths,
                        currency,
                        normalizedDimension));
    }

    private Statistics buildStatistics(
            List<Subscription> subscriptions,
            List<EntitlementPeriod> periods,
            List<Transaction> transactions,
            List<Plan> plans,
            List<Provider> providers,
            List<Category> categories,
            int months,
            String requestedCurrency,
            String dimension) {
        var now = OffsetDateTime.now();
        var currencySpends = SpendTrendAnalysis.summarizeSpend(transactions, now, months);
        var activeCurrency = SpendTrendAnalysis.resolveActiveCurrency(requestedCurrency, currencySpends);
        var providerNames = SpendTrendAnalysis.toStringMap(
                providers.stream()
                        .filter(provider -> provider.getMetadata() != null && provider.getSpec() != null)
                        .toList(),
                provider -> provider.getMetadata().getName(),
                provider -> provider.getSpec().getDisplayName());
        var categoryNames = SpendTrendAnalysis.toStringMap(
                categories.stream()
                        .filter(category -> category.getMetadata() != null && category.getSpec() != null)
                        .toList(),
                category -> category.getSpec().getId(),
                category -> category.getSpec().getDisplayName());
        var subscriptionInfo = SpendTrendAnalysis.buildSubscriptionInfo(subscriptions, periods, plans);
        var subscriptionNames = SpendTrendAnalysis.toStringMap(
                subscriptions.stream()
                        .filter(subscription -> subscription.getMetadata() != null && subscription.getSpec() != null)
                        .toList(),
                subscription -> subscription.getMetadata().getName(),
                subscription -> {
                    var info = subscriptionInfo.get(subscription.getMetadata().getName());
                    return info == null ? null : info.name();
                });
        var trend = SpendTrendAnalysis.spendTrend(
                transactions, activeCurrency, dimension, months, now, subscriptionInfo, providerNames, categoryNames);
        var rank = SpendTrendAnalysis.rankSpend(trend, 6);
        var heatmap = SpendHeatmapAnalysis.dailySpendHeatmap(
                transactions, activeCurrency, now, SpendHeatmapAnalysis.HEATMAP_WEEKS);
        var upcoming = UpcomingAnalysis.upcomingItems(periods, UpcomingAnalysis.UPCOMING_DAYS, now);
        var providerTotal = (int) subscriptions.stream()
                .filter(subscription -> subscription.getSpec() != null)
                .map(subscription -> StringUtils.hasText(subscription.getSpec().getProviderId())
                        ? subscription.getSpec().getProviderId()
                        : subscription.getSpec().getProvider())
                .filter(StringUtils::hasText)
                .distinct()
                .count();
        var renewalCount = (int)
                upcoming.stream().filter(item -> "renewal".equals(item.kind())).count();
        var expiryCount = (int)
                upcoming.stream().filter(item -> "expiry".equals(item.kind())).count();
        return new Statistics(
                currencySpends,
                activeCurrency,
                trend,
                rank,
                heatmap,
                subscriptions.size(),
                providerTotal,
                UpcomingAnalysis.countActivePeriods(periods, now),
                periods.size(),
                upcoming,
                renewalCount,
                expiryCount,
                subscriptionNames);
    }

    private Flux<EntitlementPeriod> periodsBySubscription(String subscriptionId) {
        return listActive(EntitlementPeriod.class)
                .filter(period -> period.getSpec() != null)
                .filter(period -> subscriptionId.equals(period.getSpec().getSubscriptionId()));
    }

    private Flux<Transaction> transactionsBySubscription(String subscriptionId) {
        return listActive(Transaction.class)
                .filter(transaction -> transaction.getSpec() != null)
                .filter(transaction ->
                        subscriptionId.equals(transaction.getSpec().getSubscriptionId()));
    }

    private boolean isActive(Extension item) {
        return item.getMetadata() == null || item.getMetadata().getDeletionTimestamp() == null;
    }

    private <T extends Extension> Flux<T> listActive(Class<T> type) {
        return client.listAll(type, new ListOptions(), Sort.unsorted()).filter(this::isActive);
    }
}
