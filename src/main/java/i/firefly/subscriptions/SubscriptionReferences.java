package i.firefly.subscriptions;

import i.firefly.subscriptions.model.Account;
import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.Transaction;
import java.util.List;
import java.util.Map;

/**
 * 主题端公开数据所需的关联资源快照。
 *
 * <p>由 Finder 一次性加载并复用，避免订阅列表中每条记录都单独查询关联资源。所有映射的键均为资源的资源名称或业务 ID， 只包含未删除的资源。
 *
 * @param providers 供应商资源名称与供应商映射
 * @param accounts 账户资源名称与账户映射
 * @param plans 套餐资源名称与套餐映射
 * @param categoryNames 分类业务 ID 与显示名称映射
 * @param modelNames 商业模式业务 ID 与显示名称映射
 * @param benefitTypeNames 权益类型业务 ID 与显示名称映射
 * @param tagNames 标签业务 ID 与名称映射
 * @param entitlementPeriods 订阅资源名称与该订阅的权益周期列表映射
 * @param periodTransactions 权益周期资源名称与该周期关联的交易列表映射
 * @author firefly
 */
public record SubscriptionReferences(
        Map<String, Provider> providers,
        Map<String, Account> accounts,
        Map<String, Plan> plans,
        Map<String, String> categoryNames,
        Map<String, String> modelNames,
        Map<String, String> benefitTypeNames,
        Map<String, String> tagNames,
        Map<String, List<EntitlementPeriod>> entitlementPeriods,
        Map<String, List<Transaction>> periodTransactions) {

    /**
     * 不包含任何关联资源的空快照。
     *
     * @return 空快照
     */
    public static SubscriptionReferences empty() {
        return new SubscriptionReferences(
                Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
    }
}
