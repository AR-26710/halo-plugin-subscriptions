package i.firefly.subscriptions.service;

import static i.firefly.subscriptions.endpoint.ConsoleDtos.References;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.UsedPlanIds;

import i.firefly.subscriptions.model.Account;
import i.firefly.subscriptions.model.BenefitType;
import i.firefly.subscriptions.model.Category;
import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.Model;
import i.firefly.subscriptions.model.PaymentMethod;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.Tag;
import i.firefly.subscriptions.query.PlanQuery;
import i.firefly.subscriptions.query.SettingsResourceQuery;
import i.firefly.subscriptions.query.SubscriptionQuery;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.Extension;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ListResult;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * 控制台列表与引用资源的查询服务。
 *
 * <p>所有分页、排序与过滤都下推到扩展索引，控制台只按页或按聚合结果取数据。
 *
 * @author firefly
 */
@Component
public class SubscriptionConsoleQueryService {

    private final ReactiveExtensionClient client;

    public SubscriptionConsoleQueryService(ReactiveExtensionClient client) {
        this.client = client;
    }

    /**
     * 查询控制台需要的引用资源快照。
     *
     * @return 引用资源
     */
    public Mono<References> getReferences() {
        return Mono.zip(
                        listActive(Provider.class).collectList(),
                        listActive(Account.class).collectList(),
                        listActive(Plan.class).collectList(),
                        listActive(Category.class).collectList(),
                        listActive(Model.class).collectList(),
                        listActive(BenefitType.class).collectList(),
                        listActive(PaymentMethod.class).collectList(),
                        listActive(Tag.class).collectList())
                .map(tuple -> new References(
                        tuple.getT1(),
                        tuple.getT2(),
                        tuple.getT3(),
                        tuple.getT4(),
                        tuple.getT5(),
                        tuple.getT6(),
                        tuple.getT7(),
                        tuple.getT8()));
    }

    /**
     * 分页查询订阅列表，支持名称关键字、账户与供应商过滤。
     *
     * <p>分页、排序与过滤全部下推到扩展索引，与 plugin-moments 的服务端分页方式保持一致。
     *
     * @param query 订阅列表查询参数
     * @return 分页结果
     */
    public Mono<ListResult<Subscription>> listSubscriptions(SubscriptionQuery query) {
        return resolveKeywordScope(query.getKeyword())
                .flatMap(scope -> client.listBy(
                        Subscription.class,
                        query.toListOptions(scope.accountIds(), scope.providerIds(), scope.planIds()),
                        query.toPageRequest()));
    }

    /** 预解析关键字在账户、供应商与套餐名称上的命中范围，用于构造索引 in 查询。 */
    private Mono<KeywordScope> resolveKeywordScope(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return Mono.just(new KeywordScope(List.of(), List.of(), List.of()));
        }
        var needle = keyword.trim().toLowerCase(Locale.ROOT);
        return Mono.zip(
                        listActive(Provider.class)
                                .filter(provider -> provider.getMetadata() != null && provider.getSpec() != null)
                                .filter(provider -> contains(provider.getSpec().getDisplayName(), needle))
                                .map(provider -> provider.getMetadata().getName())
                                .collectList(),
                        listActive(Account.class)
                                .filter(account -> account.getMetadata() != null && account.getSpec() != null)
                                .filter(account -> contains(account.getSpec().getName(), needle))
                                .map(account -> account.getMetadata().getName())
                                .collectList(),
                        listActive(Plan.class)
                                .filter(plan -> plan.getMetadata() != null && plan.getSpec() != null)
                                .filter(plan -> contains(plan.getSpec().getName(), needle))
                                .map(plan -> plan.getMetadata().getName())
                                .collectList())
                .map(tuple -> new KeywordScope(tuple.getT1(), tuple.getT2(), tuple.getT3()));
    }

    /**
     * 按提交的订阅资源名称顺序写入排序优先级。
     *
     * @param names 按目标顺序排列的订阅资源名称
     * @return 全部更新完成后的信号
     */
    public Mono<Void> sortSubscriptions(List<String> names) {
        if (names == null || names.isEmpty()) {
            return Mono.empty();
        }
        return Flux.fromIterable(names)
                .filter(StringUtils::hasText)
                .index()
                .concatMap(tuple -> client.fetch(Subscription.class, tuple.getT2())
                        .filter(this::isActive)
                        .filter(subscription -> subscription.getSpec() != null)
                        .flatMap(subscription -> {
                            subscription.getSpec().setPriority(tuple.getT1().intValue());
                            return client.update(subscription);
                        }))
                .then();
    }

    /**
     * 统计供应商下各账户的订阅数量，用于账户卡片展示。
     *
     * @param providerId 供应商资源名称
     * @return 账户资源名称与订阅数量映射
     */
    public Mono<Map<String, Long>> subscriptionCounts(String providerId) {
        return listActive(Subscription.class)
                .filter(subscription -> subscription.getSpec() != null)
                .filter(subscription -> matchesProvider(subscription, providerId))
                .map(subscription -> subscription.getSpec().getAccountId())
                .filter(StringUtils::hasText)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }

    /**
     * 查询账户下已使用的套餐模板，用于新增订阅时隐藏重复选项。
     *
     * @param accountId 账户资源名称
     * @param excludeName 需要排除的订阅资源名称
     * @return 已使用的套餐资源名称
     */
    public Mono<UsedPlanIds> getUsedPlanIds(String accountId, String excludeName) {
        return listActive(Subscription.class)
                .filter(subscription -> subscription.getSpec() != null)
                .filter(subscription -> accountId.equals(subscription.getSpec().getAccountId()))
                .filter(subscription -> !StringUtils.hasText(excludeName)
                        || subscription.getMetadata() == null
                        || !excludeName.equals(subscription.getMetadata().getName()))
                .map(subscription -> subscription.getSpec().getPlanId())
                .filter(StringUtils::hasText)
                .distinct()
                .collectList()
                .map(UsedPlanIds::new);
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
        if (!StringUtils.hasText(planId)) {
            return Mono.empty();
        }
        var candidatesMono = listActive(Subscription.class)
                .filter(subscription -> subscription.getMetadata() != null && subscription.getSpec() != null)
                .filter(subscription -> StringUtils.hasText(accountId)
                        ? accountId.equals(subscription.getSpec().getAccountId())
                        : StringUtils.hasText(providerId)
                                && matchesProvider(subscription, providerId)
                                && !StringUtils.hasText(subscription.getSpec().getAccountId()))
                .filter(subscription -> !StringUtils.hasText(excludeName)
                        || !excludeName.equals(subscription.getMetadata().getName()))
                .collectList();
        return candidatesMono.flatMap(candidates -> {
            if (candidates.isEmpty()) {
                return Mono.empty();
            }
            var sorted = candidates.stream()
                    .sorted(Comparator.comparing(
                                    (Subscription subscription) ->
                                            subscription.getMetadata().getCreationTimestamp(),
                                    Comparator.nullsLast(Comparator.naturalOrder()))
                            .thenComparing(
                                    subscription -> subscription.getMetadata().getName()))
                    .toList();
            var direct = sorted.stream()
                    .filter(subscription -> planId.equals(subscription.getSpec().getPlanId()))
                    .findFirst();
            if (direct.isPresent()) {
                return Mono.just(direct.get());
            }
            var candidateNames = sorted.stream()
                    .map(subscription -> subscription.getMetadata().getName())
                    .collect(Collectors.toSet());
            return listActive(EntitlementPeriod.class)
                    .filter(period -> period.getSpec() != null)
                    .filter(period -> planId.equals(period.getSpec().getPlanId()))
                    .filter(period -> !StringUtils.hasText(period.getSpec().getParentPeriodId()))
                    .filter(period -> StringUtils.hasText(period.getSpec().getSubscriptionId()))
                    .filter(period -> candidateNames.contains(period.getSpec().getSubscriptionId()))
                    .next()
                    .flatMap(period -> sorted.stream()
                            .filter(subscription -> period.getSpec()
                                    .getSubscriptionId()
                                    .equals(subscription.getMetadata().getName()))
                            .findFirst()
                            .map(Mono::just)
                            .orElseGet(Mono::empty));
        });
    }

    /**
     * 分页查询供应商下的套餐模板。
     *
     * @param query 套餐列表查询参数
     * @return 分页结果
     */
    public Mono<ListResult<Plan>> listPlans(PlanQuery query) {
        return client.listBy(Plan.class, query.toListOptions(), query.toPageRequest());
    }

    /**
     * 分页查询设置页的配置资源。
     *
     * @param query 设置资源查询参数
     * @return 分页结果
     */
    public Mono<ListResult<Object>> listSettingsResources(SettingsResourceQuery query) {
        var type = SettingsResourceQuery.resolveType(query.getKind());
        return listSettingsByType(type, query);
    }

    @SuppressWarnings("unchecked")
    private Mono<ListResult<Object>> listSettingsByType(Class<? extends Extension> type, SettingsResourceQuery query) {
        return client.listBy((Class<Extension>) type, query.toListOptions(), query.toPageRequest())
                .map(result -> new ListResult<>(
                        result.getPage(),
                        result.getSize(),
                        result.getTotal(),
                        result.getItems().stream().map(item -> (Object) item).toList()));
    }

    private static boolean matchesProvider(Subscription subscription, String providerId) {
        if (!StringUtils.hasText(providerId) || subscription.getSpec() == null) {
            return true;
        }
        var spec = subscription.getSpec();
        return providerId.equals(spec.getProviderId()) || providerId.equals(spec.getProvider());
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private boolean isActive(Extension item) {
        return item.getMetadata() == null || item.getMetadata().getDeletionTimestamp() == null;
    }

    private <T extends Extension> Flux<T> listActive(Class<T> type) {
        return client.listAll(type, new ListOptions(), Sort.unsorted()).filter(this::isActive);
    }

    private record KeywordScope(List<String> accountIds, List<String> providerIds, List<String> planIds) {}
}
