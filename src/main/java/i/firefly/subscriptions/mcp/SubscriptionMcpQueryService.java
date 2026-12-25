package i.firefly.subscriptions.mcp;

import static org.springframework.util.StringUtils.hasText;
import static run.halo.app.extension.index.query.Queries.and;
import static run.halo.app.extension.index.query.Queries.contains;
import static run.halo.app.extension.index.query.Queries.equal;
import static run.halo.app.extension.index.query.Queries.greaterThan;
import static run.halo.app.extension.index.query.Queries.in;
import static run.halo.app.extension.index.query.Queries.isNull;
import static run.halo.app.extension.index.query.Queries.lessThan;
import static run.halo.app.extension.index.query.Queries.or;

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
import i.firefly.subscriptions.model.Transaction;
import i.firefly.subscriptions.query.PageParams;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.domain.Sort;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.Extension;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.PageRequestImpl;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * 订阅插件 MCP 工具使用的只读查询。
 *
 * <p>订阅、权益周期与交易的分页和过滤都下推到扩展索引；供应商、账户、套餐等配置资源数量有限，先整体加载再在内存中过滤。
 *
 * @author firefly
 */
public class SubscriptionMcpQueryService {

    private static final int DEFAULT_PAGE_SIZE = 20;

    private static final Sort SUBSCRIPTION_SORT = Sort.by(
            Sort.Order.asc("spec.priority"),
            Sort.Order.desc("metadata.creationTimestamp"),
            Sort.Order.asc("metadata.name"));

    private static final Sort PERIOD_SORT = Sort.by(
            Sort.Order.desc("spec.startDate"),
            Sort.Order.desc("metadata.creationTimestamp"),
            Sort.Order.asc("metadata.name"));

    private static final Sort TRANSACTION_SORT = Sort.by(
            Sort.Order.desc("spec.transactionTime"),
            Sort.Order.desc("metadata.creationTimestamp"),
            Sort.Order.asc("metadata.name"));

    private final ReactiveExtensionClient client;

    public SubscriptionMcpQueryService(ReactiveExtensionClient client) {
        this.client = client;
    }

    /**
     * 分页查询订阅记录，附带当前权益周期与解析后的供应商、账户、套餐名称。
     *
     * @param keyword 名称、供应商、账户或套餐关键字，可为 {@code null}
     * @param providerId 供应商资源名称，可为 {@code null}
     * @param accountId 账户资源名称，可为 {@code null}
     * @param page 页码，从 {@code 1} 开始
     * @param size 每页数量
     * @return 分页结果
     */
    public Mono<Map<String, Object>> listSubscriptions(
            String keyword, String providerId, String accountId, int page, int size) {
        var normalizedPage = PageParams.normalizePage(page);
        var normalizedSize = PageParams.normalizeSize(size);
        return loadCatalog()
                .flatMap(catalog -> client.listBy(
                                Subscription.class,
                                subscriptionOptions(catalog, keyword, providerId, accountId),
                                PageRequestImpl.of(normalizedPage, normalizedSize, SUBSCRIPTION_SORT))
                        .flatMap(result -> {
                            var subscriptions = result.getItems().stream()
                                    .filter(this::isActive)
                                    .toList();
                            var names = subscriptions.stream()
                                    .map(SubscriptionMcpViews::name)
                                    .filter(Objects::nonNull)
                                    .toList();
                            var now = OffsetDateTime.now();
                            return periodsBySubscriptionNames(names)
                                    .map(periods -> SubscriptionMcpViews.page(
                                            result.getTotal(),
                                            normalizedPage,
                                            normalizedSize,
                                            subscriptions.stream()
                                                    .map(subscription -> SubscriptionMcpViews.subscription(
                                                            subscription,
                                                            catalog,
                                                            periods.getOrDefault(
                                                                    SubscriptionMcpViews.name(subscription), List.of()),
                                                            now))
                                                    .toList()));
                        }));
    }

    /**
     * 查询单个订阅的详情，包含套餐、全部权益周期与最近的交易记录。
     *
     * @param name 订阅资源名称
     * @param transactionLimit 需要返回的最近交易数量，{@code 0} 表示不返回交易
     * @return 订阅详情
     */
    public Mono<Map<String, Object>> getSubscription(String name, int transactionLimit) {
        return loadCatalog()
                .flatMap(catalog -> client.fetch(Subscription.class, name)
                        .filter(this::isActive)
                        .switchIfEmpty(Mono.error(SubscriptionMcpException.notFound("Subscription", name)))
                        .flatMap(subscription -> Mono.zip(
                                        periodsBySubscription(name).collectList(),
                                        transactionsBySubscription(name, transactionLimit)
                                                .collectList())
                                .map(tuple -> {
                                    var now = OffsetDateTime.now();
                                    var periods = tuple.getT1();
                                    var current = SubscriptionMcpViews.currentPeriod(periods, now);
                                    var planId = SubscriptionMcpViews.effectivePlanId(subscription.getSpec(), current);
                                    var plan = SubscriptionMcpViews.lookup(catalog.plans(), planId);
                                    var details = new LinkedHashMap<>(
                                            SubscriptionMcpViews.subscription(subscription, catalog, periods, now));
                                    details.put("plan", plan == null ? null : SubscriptionMcpViews.plan(plan));
                                    details.put(
                                            "periods",
                                            periods.stream()
                                                    .map(period -> SubscriptionMcpViews.period(
                                                            period, now, catalog.planNames()))
                                                    .toList());
                                    details.put(
                                            "transactions",
                                            tuple.getT2().stream()
                                                    .map(SubscriptionMcpViews::transaction)
                                                    .toList());
                                    return details;
                                })));
    }

    /**
     * 分页查询权益周期。
     *
     * @param subscriptionId 订阅资源名称，可为 {@code null}
     * @param status 权益状态，可为 {@code null}
     * @param from 开始时间下限（按权益开始时间过滤），可为 {@code null}
     * @param to 开始时间上限（按权益开始时间过滤），可为 {@code null}
     * @param page 页码
     * @param size 每页数量
     * @return 分页结果
     */
    public Mono<Map<String, Object>> listEntitlementPeriods(
            String subscriptionId, String status, OffsetDateTime from, OffsetDateTime to, int page, int size) {
        var normalizedPage = PageParams.normalizePage(page);
        var normalizedSize = PageParams.normalizeSize(size);
        var query = isNull("metadata.deletionTimestamp");
        if (hasText(subscriptionId)) {
            query = and(query, equal("spec.subscriptionId", subscriptionId.trim()));
        }
        if (hasText(status)) {
            query = and(query, equal("spec.status", status.trim()));
        }
        if (from != null) {
            query = and(query, greaterThan("spec.startDate", from.toInstant(), true));
        }
        if (to != null) {
            query = and(query, lessThan("spec.startDate", to.toInstant(), true));
        }
        var options = ListOptions.builder().andQuery(query).build();
        var now = OffsetDateTime.now();
        return Mono.zip(
                        planNames(),
                        client.listBy(
                                EntitlementPeriod.class,
                                options,
                                PageRequestImpl.of(normalizedPage, normalizedSize, PERIOD_SORT)))
                .map(tuple -> SubscriptionMcpViews.page(
                        tuple.getT2().getTotal(),
                        normalizedPage,
                        normalizedSize,
                        tuple.getT2().getItems().stream()
                                .filter(this::isActive)
                                .map(period -> SubscriptionMcpViews.period(period, now, tuple.getT1()))
                                .toList()));
    }

    /**
     * 分页查询交易记录。
     *
     * @param subscriptionId 订阅资源名称，可为 {@code null}
     * @param accountId 账户资源名称，可为 {@code null}
     * @param providerId 供应商资源名称，可为 {@code null}
     * @param currency 币种，可为 {@code null}
     * @param status 交易状态，可为 {@code null}
     * @param from 交易时间下限，可为 {@code null}
     * @param to 交易时间上限，可为 {@code null}
     * @param page 页码
     * @param size 每页数量
     * @return 分页结果
     */
    public Mono<Map<String, Object>> listTransactions(
            String subscriptionId,
            String accountId,
            String providerId,
            String currency,
            String status,
            OffsetDateTime from,
            OffsetDateTime to,
            int page,
            int size) {
        var normalizedPage = PageParams.normalizePage(page);
        var normalizedSize = PageParams.normalizeSize(size);
        var query = isNull("metadata.deletionTimestamp");
        if (hasText(subscriptionId)) {
            query = and(query, equal("spec.subscriptionId", subscriptionId.trim()));
        }
        if (hasText(accountId)) {
            query = and(query, equal("spec.accountId", accountId.trim()));
        }
        if (hasText(providerId)) {
            query = and(query, equal("spec.providerId", providerId.trim()));
        }
        if (hasText(currency)) {
            query = and(query, equal("spec.currency", currency.trim().toUpperCase(Locale.ROOT)));
        }
        if (hasText(status)) {
            query = and(query, equal("spec.status", status.trim()));
        }
        if (from != null) {
            query = and(query, greaterThan("spec.transactionTime", from.toInstant(), true));
        }
        if (to != null) {
            query = and(query, lessThan("spec.transactionTime", to.toInstant(), true));
        }
        var options = ListOptions.builder().andQuery(query).build();
        return client.listBy(
                        Transaction.class,
                        options,
                        PageRequestImpl.of(normalizedPage, normalizedSize, TRANSACTION_SORT))
                .map(result -> SubscriptionMcpViews.page(
                        result.getTotal(),
                        normalizedPage,
                        normalizedSize,
                        result.getItems().stream()
                                .filter(this::isActive)
                                .map(SubscriptionMcpViews::transaction)
                                .toList()));
    }

    /**
     * 分页查询配置资源，例如供应商、账户、套餐、分类等。
     *
     * @param kind 资源类型
     * @param keyword 关键字，可为 {@code null}
     * @param page 页码
     * @param size 每页数量
     * @return 分页结果
     */
    public Mono<Map<String, Object>> listCatalog(String kind, String keyword, int page, int size) {
        var normalizedKind = normalizeKind(kind);
        var normalizedPage = PageParams.normalizePage(page);
        var normalizedSize = PageParams.normalizeSize(size);
        var needle = hasText(keyword) ? keyword.trim().toLowerCase(Locale.ROOT) : null;
        return catalogItems(normalizedKind)
                .filter(item -> needle == null || matches(item, needle))
                .collectList()
                .map(items -> {
                    var sorted = new ArrayList<>(items);
                    sorted.sort((left, right) -> displayKey(left).compareToIgnoreCase(displayKey(right)));
                    var total = sorted.size();
                    var from = (int) Math.min((long) (normalizedPage - 1) * normalizedSize, total);
                    var to = Math.min(from + normalizedSize, total);
                    return SubscriptionMcpViews.page(total, normalizedPage, normalizedSize, sorted.subList(from, to));
                });
    }

    private static String displayKey(Map<String, Object> item) {
        for (var key : List.of("planName", "title", "displayName", "name")) {
            var value = item.get(key);
            if (value != null) {
                return String.valueOf(value);
            }
        }
        return "";
    }

    private Flux<Map<String, Object>> catalogItems(String kind) {
        return switch (kind) {
            case "Provider" -> listActive(Provider.class).map(SubscriptionMcpViews::provider);
            case "Account" -> listActive(Account.class).map(SubscriptionMcpViews::account);
            case "Plan" -> listActive(Plan.class).map(SubscriptionMcpViews::plan);
            case "Category" -> listActive(Category.class).map(SubscriptionMcpViews::category);
            case "Model" -> listActive(Model.class).map(SubscriptionMcpViews::model);
            case "BenefitType" -> listActive(BenefitType.class).map(SubscriptionMcpViews::benefitType);
            case "PaymentMethod" -> listActive(PaymentMethod.class).map(SubscriptionMcpViews::paymentMethod);
            case "Tag" -> listActive(Tag.class).map(SubscriptionMcpViews::tag);
            default -> Flux.error(SubscriptionMcpException.invalid("Unsupported kind: " + kind));
        };
    }

    private static boolean matches(Map<String, Object> item, String needle) {
        for (var key : List.of(
                "name", "title", "id", "description", "accountIdentifier", "providerId", "planId", "planName")) {
            var value = item.get(key);
            if (value != null && String.valueOf(value).toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeKind(String kind) {
        var normalized = kind == null
                ? ""
                : kind.trim().toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
        return switch (normalized) {
            case "provider", "providers" -> "Provider";
            case "account", "accounts" -> "Account";
            case "plan", "plans" -> "Plan";
            case "category", "categories" -> "Category";
            case "model", "models" -> "Model";
            case "benefittype", "benefittypes" -> "BenefitType";
            case "paymentmethod", "paymentmethods" -> "PaymentMethod";
            case "tag", "tags" -> "Tag";
            default -> throw SubscriptionMcpException.invalid("Unsupported kind: " + kind);
        };
    }

    private Mono<SubscriptionMcpViews.Catalog> loadCatalog() {
        return Mono.zip(
                        listActive(Provider.class).collectMap(SubscriptionMcpViews::name, provider -> provider),
                        listActive(Account.class).collectMap(SubscriptionMcpViews::name, account -> account),
                        listActive(Plan.class).collectMap(SubscriptionMcpViews::name, plan -> plan),
                        listActive(Category.class)
                                .filter(category -> category.getSpec() != null
                                        && hasText(category.getSpec().getId()))
                                .collectMap(
                                        category -> category.getSpec().getId(),
                                        category -> category.getSpec().getDisplayName()),
                        listActive(Model.class)
                                .filter(model -> model.getSpec() != null
                                        && hasText(model.getSpec().getId()))
                                .collectMap(
                                        model -> model.getSpec().getId(),
                                        model -> model.getSpec().getDisplayName()),
                        listActive(Tag.class)
                                .filter(tag -> tag.getSpec() != null
                                        && hasText(tag.getSpec().getId()))
                                .collectMap(
                                        tag -> tag.getSpec().getId(),
                                        tag -> tag.getSpec().getName()))
                .map(tuple -> {
                    var planNames = new LinkedHashMap<String, String>();
                    tuple.getT3().forEach((name, plan) -> {
                        var planName =
                                plan.getSpec() == null ? null : plan.getSpec().getName();
                        if (hasText(planName)) {
                            planNames.put(name, planName);
                        }
                    });
                    return new SubscriptionMcpViews.Catalog(
                            tuple.getT1(),
                            tuple.getT2(),
                            tuple.getT3(),
                            Map.copyOf(planNames),
                            tuple.getT4(),
                            tuple.getT5(),
                            tuple.getT6());
                });
    }

    private Mono<Map<String, String>> planNames() {
        return listActive(Plan.class)
                .filter(plan -> plan.getSpec() != null && hasText(plan.getSpec().getName()))
                .collectMap(
                        plan -> SubscriptionMcpViews.name(plan),
                        plan -> plan.getSpec().getName());
    }

    private ListOptions subscriptionOptions(
            SubscriptionMcpViews.Catalog catalog, String keyword, String providerId, String accountId) {
        var query = isNull("metadata.deletionTimestamp");
        if (hasText(accountId)) {
            query = and(query, equal("spec.accountId", accountId.trim()));
        }
        if (hasText(providerId)) {
            query = and(
                    query, or(equal("spec.providerId", providerId.trim()), equal("spec.provider", providerId.trim())));
        }
        if (hasText(keyword)) {
            var needle = keyword.trim();
            var keywordQuery = or(contains("spec.provider", needle), contains("metadata.name", needle));
            var accountIds = matchingKeys(
                    catalog.accounts(),
                    needle,
                    account ->
                            account.getSpec() == null ? null : account.getSpec().getName());
            var providerIds = matchingKeys(
                    catalog.providers(),
                    needle,
                    provider -> provider.getSpec() == null
                            ? null
                            : provider.getSpec().getDisplayName());
            var planIds = matchingKeys(
                    catalog.plans(),
                    needle,
                    plan -> plan.getSpec() == null ? null : plan.getSpec().getName());
            if (!accountIds.isEmpty()) {
                List<Object> values = List.copyOf(accountIds);
                keywordQuery = or(keywordQuery, in("spec.accountId", values));
            }
            if (!providerIds.isEmpty()) {
                List<Object> values = List.copyOf(providerIds);
                keywordQuery = or(keywordQuery, in("spec.providerId", values));
            }
            if (!planIds.isEmpty()) {
                List<Object> values = List.copyOf(planIds);
                keywordQuery = or(keywordQuery, in("spec.planId", values));
            }
            query = and(query, keywordQuery);
        }
        return ListOptions.builder().andQuery(query).build();
    }

    private static <T extends Extension> List<String> matchingKeys(
            Map<String, T> values, String needle, java.util.function.Function<T, String> nameResolver) {
        var lowered = needle.toLowerCase(Locale.ROOT);
        return values.entrySet().stream()
                .filter(entry -> {
                    var name = nameResolver.apply(entry.getValue());
                    return name != null && name.toLowerCase(Locale.ROOT).contains(lowered);
                })
                .map(Map.Entry::getKey)
                .toList();
    }

    private Flux<EntitlementPeriod> periodsBySubscription(String subscriptionId) {
        var options = ListOptions.builder()
                .andQuery(and(isNull("metadata.deletionTimestamp"), equal("spec.subscriptionId", subscriptionId)))
                .build();
        return client.listAll(EntitlementPeriod.class, options, PERIOD_SORT).filter(this::isActive);
    }

    private Mono<Map<String, List<EntitlementPeriod>>> periodsBySubscriptionNames(List<String> names) {
        if (names.isEmpty()) {
            return Mono.just(Map.of());
        }
        List<Object> values = List.copyOf(names);
        var options = ListOptions.builder()
                .andQuery(and(isNull("metadata.deletionTimestamp"), in("spec.subscriptionId", values)))
                .build();
        return client.listAll(EntitlementPeriod.class, options, PERIOD_SORT)
                .collectMultimap(
                        period ->
                                period.getSpec() == null ? "" : period.getSpec().getSubscriptionId(),
                        period -> period)
                .map(grouped -> {
                    var result = new LinkedHashMap<String, List<EntitlementPeriod>>();
                    grouped.forEach((key, periods) -> result.put(key, List.copyOf(periods)));
                    return Map.copyOf(result);
                });
    }

    private Flux<Transaction> transactionsBySubscription(String subscriptionId, int limit) {
        if (limit <= 0) {
            return Flux.empty();
        }
        var options = ListOptions.builder()
                .andQuery(and(isNull("metadata.deletionTimestamp"), equal("spec.subscriptionId", subscriptionId)))
                .build();
        return client.listAll(Transaction.class, options, TRANSACTION_SORT)
                .filter(this::isActive)
                .take(limit);
    }

    private boolean isActive(Extension item) {
        return item.getMetadata() == null || item.getMetadata().getDeletionTimestamp() == null;
    }

    private <T extends Extension> Flux<T> listActive(Class<T> type) {
        var options = ListOptions.builder()
                .andQuery(isNull("metadata.deletionTimestamp"))
                .build();
        return client.listAll(type, options, Sort.unsorted());
    }
}
