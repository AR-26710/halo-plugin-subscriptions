package i.firefly.subscriptions.service;

import static i.firefly.subscriptions.endpoint.ConsoleDtos.AppendStart;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.CascadeDeleteResult;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.References;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.Statistics;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.SubscriptionSummary;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.SyncChildrenRequest;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.SyncChildrenResult;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.UpcomingItem;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.UsedPlanIds;

import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.query.PlanQuery;
import i.firefly.subscriptions.query.SettingsResourceQuery;
import i.firefly.subscriptions.query.SubscriptionQuery;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListResult;

/**
 * 控制台聚合查询与业务动作的统一入口。
 *
 * <p>按职责委派给列表查询、统计聚合与权益周期动作三个服务，保持控制台接口的调用方式不变。
 *
 * @author firefly
 */
@Component
public class SubscriptionConsoleService {

    public static final int DEFAULT_STATISTICS_MONTHS = SubscriptionStatisticsService.DEFAULT_STATISTICS_MONTHS;

    private final SubscriptionConsoleQueryService queryService;

    private final SubscriptionStatisticsService statisticsService;

    private final EntitlementPeriodActionService periodActionService;

    public SubscriptionConsoleService(
            SubscriptionConsoleQueryService queryService,
            SubscriptionStatisticsService statisticsService,
            EntitlementPeriodActionService periodActionService) {
        this.queryService = queryService;
        this.statisticsService = statisticsService;
        this.periodActionService = periodActionService;
    }

    /**
     * 查询控制台需要的引用资源快照。
     *
     * @return 引用资源
     */
    public Mono<References> getReferences() {
        return queryService.getReferences();
    }

    /**
     * 分页查询订阅列表，支持名称关键字、账户与供应商过滤。
     *
     * @param query 订阅列表查询参数
     * @return 分页结果
     */
    public Mono<ListResult<Subscription>> listSubscriptions(SubscriptionQuery query) {
        return queryService.listSubscriptions(query);
    }

    /**
     * 按提交的订阅资源名称顺序写入排序优先级。
     *
     * @param names 按目标顺序排列的订阅资源名称
     * @return 全部更新完成后的信号
     */
    public Mono<Void> sortSubscriptions(List<String> names) {
        return queryService.sortSubscriptions(names);
    }

    /**
     * 统计供应商下各账户的订阅数量，用于账户卡片展示。
     *
     * @param providerId 供应商资源名称
     * @return 账户资源名称与订阅数量映射
     */
    public Mono<Map<String, Long>> subscriptionCounts(String providerId) {
        return queryService.subscriptionCounts(providerId);
    }

    /**
     * 查询账户下已使用的套餐模板，用于新增订阅时隐藏重复选项。
     *
     * @param accountId 账户资源名称
     * @param excludeName 需要排除的订阅资源名称
     * @return 已使用的套餐资源名称
     */
    public Mono<UsedPlanIds> getUsedPlanIds(String accountId, String excludeName) {
        return queryService.getUsedPlanIds(accountId, excludeName);
    }

    /**
     * 查询订阅详情页侧栏需要的汇总指标。
     *
     * @param name 订阅资源名称
     * @return 汇总指标
     */
    public Mono<SubscriptionSummary> getSubscriptionSummary(String name) {
        return statisticsService.getSubscriptionSummary(name);
    }

    /**
     * 查找同一账户或供应商下使用指定套餐模板的订阅。
     *
     * @param accountId 账户资源名称
     * @param providerId 供应商资源名称
     * @param planId 套餐资源名称
     * @param excludeName 需要排除的订阅资源名称
     * @return 命中的订阅，未找到时为 {@code null}
     */
    public Mono<Subscription> findSubscriptionUsingPlan(
            String accountId, String providerId, String planId, String excludeName) {
        return queryService.findSubscriptionUsingPlan(accountId, providerId, planId, excludeName);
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
        return statisticsService.getStatistics(months, currency, dimension);
    }

    /**
     * 查询指定天数内即将续费和到期的订阅事项。
     *
     * @param days 未来天数窗口
     * @return 按时间排序的即将到期/续费事项
     */
    public Mono<List<UpcomingItem>> getUpcoming(int days) {
        return statisticsService.getUpcoming(days);
    }

    /**
     * 计算追加权益周期时应从哪个时间点开始。
     *
     * @param subscriptionId 订阅资源名称，优先使用
     * @param planId 套餐资源名称
     * @param accountId 账户资源名称
     * @param providerId 供应商资源名称
     * @return 最晚结束时间，未找到时为 {@code null}
     */
    public Mono<AppendStart> getAppendStart(String subscriptionId, String planId, String accountId, String providerId) {
        return periodActionService.getAppendStart(subscriptionId, planId, accountId, providerId);
    }

    /**
     * 分页查询供应商下的套餐模板。
     *
     * @param query 套餐列表查询参数
     * @return 分页结果
     */
    public Mono<ListResult<Plan>> listPlans(PlanQuery query) {
        return queryService.listPlans(query);
    }

    /**
     * 分页查询设置页的配置资源。
     *
     * @param query 设置资源查询参数
     * @return 分页结果
     */
    public Mono<ListResult<Object>> listSettingsResources(SettingsResourceQuery query) {
        return queryService.listSettingsResources(query);
    }

    /**
     * 同步主周期的随附会员周期时间与状态。
     *
     * @param parentName 主周期资源名称
     * @param request 需要同步的字段
     * @return 同步结果
     */
    public Mono<SyncChildrenResult> syncChildren(String parentName, SyncChildrenRequest request) {
        return periodActionService.syncChildren(parentName, request);
    }

    /**
     * 级联删除权益周期及其关联交易，并清理没有剩余周期的自动订阅。
     *
     * @param name 权益周期资源名称
     * @return 删除结果
     */
    public Mono<CascadeDeleteResult> deletePeriodCascade(String name) {
        return periodActionService.deletePeriodCascade(name);
    }
}
