package i.firefly.subscriptions.endpoint;

import i.firefly.subscriptions.model.Account;
import i.firefly.subscriptions.model.BenefitType;
import i.firefly.subscriptions.model.Category;
import i.firefly.subscriptions.model.Model;
import i.firefly.subscriptions.model.PaymentMethod;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.Tag;
import java.util.List;
import java.util.Map;

/**
 * 控制台自定义接口的数据结构。
 *
 * <p>只描述聚合查询与业务动作需要的响应体，资源本身仍复用插件已有的扩展模型。
 *
 * @author firefly
 */
public final class ConsoleDtos {

    private ConsoleDtos() {}

    /** 引用资源快照，用于控制台的名称映射与下拉选项。 */
    public record References(
            List<Provider> providers,
            List<Account> accounts,
            List<Plan> plans,
            List<Category> categories,
            List<Model> models,
            List<BenefitType> benefitTypes,
            List<PaymentMethod> paymentMethods,
            List<Tag> tags) {}

    /** 订阅详情页的汇总指标。 */
    public record SubscriptionSummary(
            int activePeriodCount,
            int periodCount,
            int upcomingCount,
            int renewalCount,
            int expiryCount,
            long transactionCount,
            List<CurrencySpend> spendGroups) {}

    /** 按币种汇总的实付金额。 */
    public record CurrencySpend(
            String currency, double total, double currentMonth, double monthlyAverage, int transactionCount) {}

    /** 支出趋势中的单个维度分组。 */
    public record SpendSegment(String key, String label, double amount, int transactionCount) {}

    /** 月度支出趋势。 */
    public record SpendTrendPoint(
            String key, String label, double total, int transactionCount, List<SpendSegment> segments) {}

    /** 支出排行条目。 */
    public record SpendRankEntry(
            String key, String label, double amount, int transactionCount, double share, boolean other) {}

    /** 热力图单元格。 */
    public record HeatmapCell(
            String date, int week, int weekday, double amount, int transactionCount, int level, boolean future) {}

    /** 热力图月份标签。 */
    public record HeatmapMonthLabel(int week, String label) {}

    /** 每日支出热力图。 */
    public record HeatmapData(
            List<HeatmapCell> cells, List<HeatmapMonthLabel> monthLabels, double maxAmount, int weeks) {}

    /** 未来待处理事项。 */
    public record UpcomingItem(
            String key,
            String periodName,
            String subscriptionId,
            String subscriptionName,
            String planId,
            String kind,
            String date,
            long timestamp,
            int daysLeft,
            Double amount,
            String currency,
            String providerId,
            String providerName,
            String accountId,
            String accountName) {}

    /** 统计页的完整响应。 */
    public record Statistics(
            List<CurrencySpend> currencySpends,
            String activeCurrency,
            List<SpendTrendPoint> trend,
            List<SpendRankEntry> rank,
            HeatmapData heatmap,
            int subscriptionTotal,
            int providerTotal,
            int activeEntitlements,
            int periodTotal,
            List<UpcomingItem> upcoming,
            int renewalCount,
            int expiryCount,
            Map<String, String> subscriptionNames) {}

    /** 顺延追加时使用的起始时间。 */
    public record AppendStart(String start) {}

    /** 同步随附权益周期时提交的字段。 */
    public record SyncChildrenRequest(String startDate, String endDate, String status, String source) {}

    /** 同步随附权益周期的结果。 */
    public record SyncChildrenResult(int updated) {}

    /** 级联删除权益周期的结果。 */
    public record CascadeDeleteResult(int deletedPeriods, int deletedTransactions, int deletedSubscriptions) {}

    /** 账户下已使用的套餐模板。 */
    public record UsedPlanIds(List<String> planIds) {}

    /** 按套餐模板查找可复用的订阅。 */
    public record FoundSubscription(Subscription subscription) {}

    /** 调整订阅排序时提交的订阅资源名称，按目标顺序排列。 */
    public record SortRequest(List<String> names) {}
}
