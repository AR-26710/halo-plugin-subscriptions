package i.firefly.subscriptions.mcp;

import static i.firefly.subscriptions.mcp.SubscriptionMcpArguments.decimal;
import static i.firefly.subscriptions.mcp.SubscriptionMcpArguments.flag;
import static i.firefly.subscriptions.mcp.SubscriptionMcpArguments.has;
import static i.firefly.subscriptions.mcp.SubscriptionMcpArguments.integer;
import static i.firefly.subscriptions.mcp.SubscriptionMcpArguments.requireText;
import static i.firefly.subscriptions.mcp.SubscriptionMcpArguments.text;
import static i.firefly.subscriptions.mcp.SubscriptionMcpArguments.timestamp;
import static org.springframework.util.StringUtils.hasText;
import static run.halo.app.extension.index.query.Queries.and;
import static run.halo.app.extension.index.query.Queries.equal;
import static run.halo.app.extension.index.query.Queries.isNull;

import i.firefly.subscriptions.common.BillingCycles;
import i.firefly.subscriptions.common.Currencies;
import i.firefly.subscriptions.endpoint.ConsoleDtos.CascadeDeleteResult;
import i.firefly.subscriptions.model.Account;
import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.EntitlementPeriodSpec;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.PlanPrice;
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.SubscriptionSpec;
import i.firefly.subscriptions.model.Transaction;
import i.firefly.subscriptions.model.TransactionSpec;
import i.firefly.subscriptions.service.SubscriptionConsoleService;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Sort;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * 订阅插件 MCP 工具使用的写入操作。
 *
 * <p>写入逻辑与控制台保持一致：订阅只保存关联关系，权益周期承载实际有效期，交易记录实际扣费；创建权益周期时会校验同一账户下套餐模板的 唯一性，并按套餐计费周期推导默认结束时间。
 *
 * @author firefly
 */
public class SubscriptionMcpCommandService {

    private static final Set<String> PERIOD_TYPES =
            Set.of("trial", "promotional", "regular", "extension", "manual_adjustment", "gift", "compensation");

    private static final Set<String> PERIOD_SOURCES = Set.of(
            "purchase",
            "trial_signup",
            "auto_renewal",
            "manual_renewal",
            "gift",
            "promotion",
            "manual_adjustment",
            "compensation",
            "refund");

    private static final Set<String> PERIOD_STATUSES = Set.of("pending", "active", "expired", "revoked", "paused");

    private static final Set<String> TRANSACTION_TYPES = Set.of(
            "charge", "refund", "partial_refund", "gift", "manual_adjustment", "trial_conversion", "usage_credit");

    private static final Set<String> PRICE_TYPES =
            Set.of("standard", "promotional", "discounted", "trial", "free", "custom");

    private static final Set<String> TRANSACTION_STATUSES =
            Set.of("pending", "completed", "failed", "cancelled", "refunded", "partially_refunded", "processing");

    /** 与 {@code EntitlementPeriodSpec.name} 的 maxLength 保持一致。 */
    private static final int MAX_PERIOD_NAME_LENGTH = 100;

    /** 与 {@code TransactionSpec.name} 的 maxLength 保持一致。 */
    private static final int MAX_TRANSACTION_NAME_LENGTH = 100;

    /** 与 {@code EntitlementPeriodSpec.membershipTier} 的 maxLength 保持一致。 */
    private static final int MAX_MEMBERSHIP_TIER_LENGTH = 64;

    /** 与备注字段的 maxLength 保持一致。 */
    private static final int MAX_DESCRIPTION_LENGTH = 1000;

    private final ReactiveExtensionClient client;

    private final SubscriptionConsoleService consoleService;

    private final SubscriptionMcpQueryService queryService;

    public SubscriptionMcpCommandService(
            ReactiveExtensionClient client,
            SubscriptionConsoleService consoleService,
            SubscriptionMcpQueryService queryService) {
        this.client = client;
        this.consoleService = consoleService;
        this.queryService = queryService;
    }

    /**
     * 新建订阅记录，仅保存供应商、账户与套餐的关联关系。
     *
     * @param arguments 工具参数
     * @return 创建结果
     */
    public Mono<Map<String, Object>> createSubscription(Map<String, Object> arguments) {
        return Mono.defer(() -> {
            var providerId = requireText(arguments, "providerId");
            var accountId = text(arguments, "accountId");
            var planId = text(arguments, "planId");
            var iconImage = text(arguments, "iconImage");
            var priority = integer(arguments, "priority");
            Mono<Account> accountMono = accountId == null ? Mono.empty() : requireAccount(accountId);
            Mono<Plan> planMono = planId == null ? Mono.empty() : requirePlan(planId);
            return requireProvider(providerId)
                    .flatMap(provider -> optional(accountMono)
                            .flatMap(account -> optional(planMono)
                                    .flatMap(plan -> createSubscription(
                                            provider, account.orElse(null), plan.orElse(null), iconImage, priority))));
        });
    }

    /**
     * 更新订阅的关联关系、图标或排序优先级。
     *
     * @param arguments 工具参数
     * @return 更新结果
     */
    public Mono<Map<String, Object>> updateSubscription(Map<String, Object> arguments) {
        return Mono.defer(() -> {
            var name = requireText(arguments, "name");
            if (!has(arguments, "accountId")
                    && !has(arguments, "providerId")
                    && !has(arguments, "planId")
                    && !has(arguments, "iconImage")
                    && !has(arguments, "priority")) {
                return Mono.error(SubscriptionMcpException.invalid(
                        "Provide at least one of accountId, providerId, planId, iconImage or priority"));
            }
            return requireSubscription(name)
                    .flatMap(subscription -> applyAccountChange(subscription, arguments))
                    .flatMap(subscription -> applyProviderChange(subscription, arguments))
                    .flatMap(subscription -> applyPlanChange(subscription, arguments))
                    .flatMap(subscription -> applySimpleChanges(subscription, arguments))
                    .flatMap(client::update)
                    .flatMap(updated -> queryService.getSubscription(name, 0))
                    .map(view -> {
                        var result = new LinkedHashMap<String, Object>();
                        result.put("updated", true);
                        result.put("subscription", view);
                        return result;
                    });
        });
    }

    /**
     * 删除订阅记录。
     *
     * @param name 订阅资源名称
     * @param cascade 是否先删除全部权益周期及其交易
     * @return 删除结果
     */
    public Mono<Map<String, Object>> deleteSubscription(String name, boolean cascade) {
        return requireSubscription(name).flatMap(subscription -> {
            if (!cascade) {
                return client.delete(subscription).map(deleted -> {
                    var result = new LinkedHashMap<String, Object>();
                    result.put("deleted", true);
                    result.put("cascade", false);
                    result.put("subscription", name);
                    return (Map<String, Object>) result;
                });
            }
            return periodsBySubscription(name)
                    .filter(period -> period.getSpec() == null
                            || !hasText(period.getSpec().getParentPeriodId()))
                    .concatMap(period -> consoleService.deletePeriodCascade(SubscriptionMcpViews.name(period)))
                    .collectList()
                    .flatMap(deletedPeriods -> client.delete(subscription).map(deleted -> {
                        var result = new LinkedHashMap<String, Object>();
                        result.put("deleted", true);
                        result.put("cascade", true);
                        result.put("subscription", name);
                        result.put("deletedPeriods", sum(deletedPeriods, CascadeDeleteResult::deletedPeriods));
                        result.put(
                                "deletedTransactions", sum(deletedPeriods, CascadeDeleteResult::deletedTransactions));
                        result.put(
                                "deletedSubscriptions", sum(deletedPeriods, CascadeDeleteResult::deletedSubscriptions));
                        return (Map<String, Object>) result;
                    }));
        });
    }

    /**
     * 为订阅新增一条权益周期，可选同时记录本次扣费交易。
     *
     * @param arguments 工具参数
     * @return 创建结果
     */
    public Mono<Map<String, Object>> createEntitlementPeriod(Map<String, Object> arguments) {
        return Mono.defer(() -> {
            var subscriptionId = requireText(arguments, "subscriptionId");
            var explicitName = text(arguments, "name");
            var startDate = timestamp(arguments, "startDate");
            var endDate = timestamp(arguments, "endDate");
            var billingCycle = text(arguments, "billingCycle");
            var periodType = defaultText(text(arguments, "periodType"), "regular");
            var source = defaultText(text(arguments, "source"), "purchase");
            var status = defaultText(text(arguments, "status"), "active");
            var autoRenew = flag(arguments, "autoRenew", false);
            var nextBillingDate = timestamp(arguments, "nextBillingDate");
            var membershipTier = text(arguments, "membershipTier");
            var description = text(arguments, "description");
            var originalAmount = decimal(arguments, "originalAmount");
            var actualAmount = decimal(arguments, "actualAmount");
            var currency = text(arguments, "currency");
            var transactionTime = timestamp(arguments, "transactionTime");
            var transactionName = text(arguments, "transactionName");
            var transactionType = defaultText(text(arguments, "transactionType"), "charge");
            var priceType = defaultText(text(arguments, "priceType"), "standard");
            var paymentMethod = text(arguments, "paymentMethod");
            var paymentAccount = text(arguments, "paymentAccount");
            var transactionDescription = text(arguments, "transactionDescription");
            requireChoice(periodType, PERIOD_TYPES, "periodType");
            requireChoice(source, PERIOD_SOURCES, "source");
            requireChoice(status, PERIOD_STATUSES, "status");
            requireChoice(transactionType, TRANSACTION_TYPES, "transactionType");
            requireChoice(priceType, PRICE_TYPES, "priceType");
            requireMaxLength(explicitName, MAX_PERIOD_NAME_LENGTH, "name");
            requireMaxLength(transactionName, MAX_TRANSACTION_NAME_LENGTH, "transactionName");
            requireMaxLength(membershipTier, MAX_MEMBERSHIP_TIER_LENGTH, "membershipTier");
            requireMaxLength(description, MAX_DESCRIPTION_LENGTH, "description");
            requireMaxLength(transactionDescription, MAX_DESCRIPTION_LENGTH, "transactionDescription");
            if (originalAmount != null && originalAmount < 0) {
                throw SubscriptionMcpException.invalid("originalAmount must not be negative");
            }
            if (actualAmount != null && actualAmount < 0) {
                throw SubscriptionMcpException.invalid("actualAmount must not be negative");
            }
            return requireSubscription(subscriptionId).flatMap(subscription -> {
                var subscriptionSpec = subscription.getSpec();
                var accountId = subscriptionSpec == null ? null : subscriptionSpec.getAccountId();
                var providerId = subscriptionSpec == null ? null : subscriptionSpec.getProviderId();
                var planId = subscriptionSpec == null ? null : subscriptionSpec.getPlanId();
                Mono<Plan> planMono = hasText(planId) ? requirePlan(planId) : Mono.empty();
                return optional(planMono).flatMap(planHolder -> {
                    var plan = planHolder.orElse(null);
                    Mono<Void> conflictCheck = hasText(planId) && hasText(accountId)
                            ? consoleService
                                    .findSubscriptionUsingPlan(accountId, providerId, planId, subscriptionId)
                                    .flatMap(conflict -> Mono.<Void>error(SubscriptionMcpException.conflict(
                                            "Plan " + planId + " is already used by subscription "
                                                    + SubscriptionMcpViews.name(conflict))))
                                    .then()
                            : Mono.empty();
                    return conflictCheck.then(Mono.defer(() -> {
                        var now = OffsetDateTime.now();
                        return resolvePeriodStart(startDate, subscriptionId, now)
                                .flatMap(start -> {
                                    var price = selectPrice(plan, billingCycle);
                                    var end = endDate != null
                                            ? endDate
                                            : BillingCycles.nextCycleEnd(
                                                    start,
                                                    price == null ? null : price.getBillingCycle(),
                                                    price == null ? null : price.getCustomInterval(),
                                                    price == null ? null : price.getCustomIntervalUnit());
                                    if (end == null) {
                                        return Mono.error(SubscriptionMcpException.invalid(
                                                "endDate is required because the billing cycle cannot be derived"));
                                    }
                                    if (!end.isAfter(start)) {
                                        return Mono.error(SubscriptionMcpException.invalid(
                                                "endDate must be later than startDate"));
                                    }
                                    var periodSpec = new EntitlementPeriodSpec();
                                    periodSpec.setName(explicitName != null ? explicitName : defaultPeriodName(plan));
                                    periodSpec.setSubscriptionId(subscriptionId);
                                    periodSpec.setAccountId(accountId);
                                    periodSpec.setProviderId(providerId);
                                    periodSpec.setPlanId(planId);
                                    periodSpec.setStartDate(start);
                                    periodSpec.setEndDate(end);
                                    periodSpec.setPeriodType(periodType);
                                    periodSpec.setSource(source);
                                    periodSpec.setStatus(status);
                                    periodSpec.setAutoRenew(autoRenew);
                                    periodSpec.setNextBillingDate(nextBillingDate);
                                    periodSpec.setMembershipTier(membershipTier);
                                    periodSpec.setDescription(description);
                                    var period = new EntitlementPeriod();
                                    period.setMetadata(metadata("entitlement-period-"));
                                    period.setSpec(periodSpec);
                                    var resolvedCurrency = Currencies.normalize(
                                            currency != null
                                                    ? currency
                                                    : plan == null || plan.getSpec() == null
                                                            ? null
                                                            : plan.getSpec().getCurrency());
                                    return client.create(period).flatMap(created -> {
                                        var planNames = planNames(plan);
                                        if (originalAmount == null) {
                                            return Mono.just(periodResponse(created, null, now, planNames));
                                        }
                                        return createTransactionForPeriod(
                                                        subscription,
                                                        created,
                                                        transactionName,
                                                        originalAmount,
                                                        actualAmount,
                                                        resolvedCurrency,
                                                        transactionTime == null ? now : transactionTime,
                                                        transactionType,
                                                        priceType,
                                                        paymentMethod,
                                                        paymentAccount,
                                                        transactionDescription)
                                                .map(transaction ->
                                                        periodResponse(created, transaction, now, planNames));
                                    });
                                });
                    }));
                });
            });
        });
    }

    /**
     * 更新权益周期的有效期、状态、续费标记或备注。
     *
     * @param arguments 工具参数
     * @return 更新结果
     */
    public Mono<Map<String, Object>> updateEntitlementPeriod(Map<String, Object> arguments) {
        return Mono.defer(() -> {
            var name = requireText(arguments, "name");
            var fields = List.of(
                    "title",
                    "status",
                    "periodType",
                    "source",
                    "startDate",
                    "endDate",
                    "nextBillingDate",
                    "autoRenew",
                    "membershipTier",
                    "description",
                    "estimatedNextBillingAmount",
                    "estimatedNextBillingCurrency");
            if (fields.stream().noneMatch(field -> has(arguments, field))) {
                return Mono.error(SubscriptionMcpException.invalid("Provide at least one field to update"));
            }
            return requirePeriod(name).flatMap(period -> {
                var spec = period.getSpec() == null ? new EntitlementPeriodSpec() : period.getSpec();
                period.setSpec(spec);
                if (has(arguments, "title")) {
                    var title = requireText(arguments, "title");
                    requireMaxLength(title, MAX_PERIOD_NAME_LENGTH, "title");
                    spec.setName(title);
                }
                if (has(arguments, "status")) {
                    spec.setStatus(requireChoice(requireText(arguments, "status"), PERIOD_STATUSES, "status"));
                }
                if (has(arguments, "periodType")) {
                    spec.setPeriodType(requireChoice(requireText(arguments, "periodType"), PERIOD_TYPES, "periodType"));
                }
                if (has(arguments, "source")) {
                    spec.setSource(requireChoice(requireText(arguments, "source"), PERIOD_SOURCES, "source"));
                }
                if (has(arguments, "startDate")) {
                    var startDate = timestamp(arguments, "startDate");
                    if (startDate == null) {
                        throw SubscriptionMcpException.invalid("startDate must not be blank");
                    }
                    spec.setStartDate(startDate);
                }
                if (has(arguments, "endDate")) {
                    var endDate = timestamp(arguments, "endDate");
                    if (endDate == null) {
                        throw SubscriptionMcpException.invalid("endDate must not be blank");
                    }
                    spec.setEndDate(endDate);
                }
                if (has(arguments, "nextBillingDate")) {
                    spec.setNextBillingDate(timestamp(arguments, "nextBillingDate"));
                }
                if (has(arguments, "autoRenew")) {
                    spec.setAutoRenew(flag(arguments, "autoRenew", false));
                }
                if (has(arguments, "membershipTier")) {
                    var membershipTier = text(arguments, "membershipTier");
                    requireMaxLength(membershipTier, MAX_MEMBERSHIP_TIER_LENGTH, "membershipTier");
                    spec.setMembershipTier(membershipTier);
                }
                if (has(arguments, "description")) {
                    var description = text(arguments, "description");
                    requireMaxLength(description, MAX_DESCRIPTION_LENGTH, "description");
                    spec.setDescription(description);
                }
                if (has(arguments, "estimatedNextBillingAmount")) {
                    spec.setEstimatedNextBillingAmount(decimal(arguments, "estimatedNextBillingAmount"));
                }
                if (has(arguments, "estimatedNextBillingCurrency")) {
                    spec.setEstimatedNextBillingCurrency(
                            Currencies.normalize(text(arguments, "estimatedNextBillingCurrency")));
                }
                if (spec.getStartDate() != null
                        && spec.getEndDate() != null
                        && !spec.getEndDate().isAfter(spec.getStartDate())) {
                    throw SubscriptionMcpException.invalid("endDate must be later than startDate");
                }
                return client.update(period)
                        .flatMap(updated -> planNames(updated).map(planNames -> {
                            var result = new LinkedHashMap<String, Object>();
                            result.put("updated", true);
                            result.put("period", SubscriptionMcpViews.period(updated, OffsetDateTime.now(), planNames));
                            return (Map<String, Object>) result;
                        }));
            });
        });
    }

    /**
     * 级联删除权益周期。
     *
     * @param name 权益周期资源名称
     * @return 删除结果
     */
    public Mono<Map<String, Object>> deleteEntitlementPeriod(String name) {
        return requirePeriod(name)
                .flatMap(period -> consoleService.deletePeriodCascade(name))
                .map(result -> {
                    var response = new LinkedHashMap<String, Object>();
                    response.put("deleted", true);
                    response.put("deletedPeriods", result.deletedPeriods());
                    response.put("deletedTransactions", result.deletedTransactions());
                    response.put("deletedSubscriptions", result.deletedSubscriptions());
                    return response;
                });
    }

    /**
     * 记录一笔交易，可关联订阅与权益周期。
     *
     * @param arguments 工具参数
     * @return 创建结果
     */
    public Mono<Map<String, Object>> createTransaction(Map<String, Object> arguments) {
        return Mono.defer(() -> {
            var name = requireText(arguments, "name");
            var subscriptionId = text(arguments, "subscriptionId");
            var periodId = text(arguments, "entitlementPeriodId");
            var originalAmount = decimal(arguments, "originalAmount");
            if (originalAmount == null) {
                throw SubscriptionMcpException.invalid("originalAmount is required");
            }
            var actualAmount = decimal(arguments, "actualAmount");
            var transactionType = defaultText(text(arguments, "transactionType"), "charge");
            var priceType = defaultText(text(arguments, "priceType"), "standard");
            var status = defaultText(text(arguments, "status"), "completed");
            requireChoice(transactionType, TRANSACTION_TYPES, "transactionType");
            requireChoice(priceType, PRICE_TYPES, "priceType");
            requireChoice(status, TRANSACTION_STATUSES, "status");
            requireMaxLength(name, MAX_TRANSACTION_NAME_LENGTH, "name");
            validateAmounts(originalAmount, actualAmount);
            var currency = Currencies.normalize(text(arguments, "currency"));
            var transactionTime = timestamp(arguments, "transactionTime");
            var paymentMethod = text(arguments, "paymentMethod");
            var paymentAccount = text(arguments, "paymentAccount");
            var description = text(arguments, "description");
            requireMaxLength(description, MAX_DESCRIPTION_LENGTH, "description");
            var transactionReference = text(arguments, "transactionReference");
            Mono<Subscription> subscriptionMono =
                    subscriptionId == null ? Mono.empty() : requireSubscription(subscriptionId);
            Mono<EntitlementPeriod> periodMono = periodId == null ? Mono.empty() : requirePeriod(periodId);
            return optional(subscriptionMono)
                    .flatMap(subscriptionHolder -> optional(periodMono).flatMap(periodHolder -> {
                        var subscription = subscriptionHolder.orElse(null);
                        var period = periodHolder.orElse(null);
                        if (subscription != null && period != null) {
                            var periodSubscriptionId = period.getSpec() == null
                                    ? null
                                    : period.getSpec().getSubscriptionId();
                            if (hasText(periodSubscriptionId)
                                    && !periodSubscriptionId.equals(SubscriptionMcpViews.name(subscription))) {
                                throw SubscriptionMcpException.invalid(
                                        "Entitlement period " + periodId + " belongs to another subscription");
                            }
                        }
                        var subscriptionSpec = subscription == null ? null : subscription.getSpec();
                        var periodSpec = period == null ? null : period.getSpec();
                        var spec = new TransactionSpec();
                        spec.setName(name);
                        spec.setTransactionType(transactionType);
                        spec.setPriceType(priceType);
                        spec.setStatus(status);
                        spec.setOriginalAmount(originalAmount);
                        spec.setActualAmount(actualAmount != null ? actualAmount : originalAmount);
                        spec.setDiscountAmount(actualAmount != null ? originalAmount - actualAmount : null);
                        spec.setCurrency(currency);
                        spec.setTransactionTime(transactionTime == null ? OffsetDateTime.now() : transactionTime);
                        spec.setSubscriptionId(subscription == null ? null : SubscriptionMcpViews.name(subscription));
                        spec.setEntitlementPeriodId(period == null ? null : SubscriptionMcpViews.name(period));
                        spec.setAccountId(
                                subscriptionSpec != null
                                        ? subscriptionSpec.getAccountId()
                                        : periodSpec == null ? null : periodSpec.getAccountId());
                        spec.setProviderId(
                                subscriptionSpec != null
                                        ? subscriptionSpec.getProviderId()
                                        : periodSpec == null ? null : periodSpec.getProviderId());
                        if (periodSpec != null) {
                            spec.setEntitlementStart(periodSpec.getStartDate());
                            spec.setEntitlementEnd(periodSpec.getEndDate());
                            spec.setDurationType("billing_cycle");
                        }
                        spec.setPaymentMethod(paymentMethod);
                        spec.setPaymentAccount(paymentAccount);
                        spec.setDescription(description);
                        spec.setTransactionReference(transactionReference);
                        var transaction = new Transaction();
                        transaction.setMetadata(metadata("transaction-"));
                        transaction.setSpec(spec);
                        return client.create(transaction).map(created -> {
                            var result = new LinkedHashMap<String, Object>();
                            result.put("created", true);
                            result.put("transaction", SubscriptionMcpViews.transaction(created));
                            return (Map<String, Object>) result;
                        });
                    }));
        });
    }

    /**
     * 删除单条交易记录。
     *
     * @param name 交易资源名称
     * @return 删除结果
     */
    public Mono<Map<String, Object>> deleteTransaction(String name) {
        return requireTransaction(name)
                .flatMap(transaction -> client.delete(transaction).map(deleted -> {
                    var result = new LinkedHashMap<String, Object>();
                    result.put("deleted", true);
                    result.put("transaction", SubscriptionMcpViews.transaction(transaction));
                    return (Map<String, Object>) result;
                }));
    }

    private Mono<Map<String, Object>> createSubscription(
            Provider provider, Account account, Plan plan, String iconImage, Integer priority) {
        var providerId = SubscriptionMcpViews.name(provider);
        var spec = new SubscriptionSpec();
        spec.setProviderId(providerId);
        spec.setProvider(provider.getSpec() == null ? null : provider.getSpec().getDisplayName());
        if (account != null) {
            var accountProviderId =
                    account.getSpec() == null ? null : account.getSpec().getProviderId();
            if (hasText(accountProviderId) && !accountProviderId.equals(providerId)) {
                return Mono.error(SubscriptionMcpException.invalid(
                        "Account " + SubscriptionMcpViews.name(account) + " belongs to provider " + accountProviderId));
            }
            spec.setAccountId(SubscriptionMcpViews.name(account));
        }
        if (plan != null) {
            var planProviderId = plan.getSpec() == null ? null : plan.getSpec().getProviderId();
            if (hasText(planProviderId) && !planProviderId.equals(providerId)) {
                return Mono.error(SubscriptionMcpException.invalid(
                        "Plan " + SubscriptionMcpViews.name(plan) + " belongs to provider " + planProviderId));
            }
            spec.setPlanId(SubscriptionMcpViews.name(plan));
        }
        if (iconImage != null) {
            spec.setIconImage(iconImage);
        }
        if (priority != null) {
            spec.setPriority(priority);
        }
        var subscription = new Subscription();
        subscription.setMetadata(metadata("subscription-"));
        subscription.setSpec(spec);
        return client.create(subscription)
                .flatMap(created -> queryService.getSubscription(SubscriptionMcpViews.name(created), 0))
                .map(view -> {
                    var result = new LinkedHashMap<String, Object>();
                    result.put("created", true);
                    result.put("subscription", view);
                    return result;
                });
    }

    private Mono<Subscription> applyAccountChange(Subscription subscription, Map<String, Object> arguments) {
        if (!has(arguments, "accountId")) {
            return Mono.just(subscription);
        }
        var spec = ensureSpec(subscription);
        var accountId = text(arguments, "accountId");
        if (accountId == null) {
            spec.setAccountId(null);
            return Mono.just(subscription);
        }
        return requireAccount(accountId).flatMap(account -> {
            var accountProviderId =
                    account.getSpec() == null ? null : account.getSpec().getProviderId();
            var explicitProviderId = text(arguments, "providerId");
            if (hasText(accountProviderId)) {
                if (explicitProviderId != null && !explicitProviderId.equals(accountProviderId)) {
                    return Mono.error(SubscriptionMcpException.invalid("Account " + accountId + " belongs to provider "
                            + accountProviderId + ", not " + explicitProviderId));
                }
                spec.setProviderId(accountProviderId);
            } else if (explicitProviderId != null) {
                spec.setProviderId(explicitProviderId);
            }
            spec.setAccountId(SubscriptionMcpViews.name(account));
            return syncProviderText(spec).thenReturn(subscription);
        });
    }

    private Mono<Subscription> applyProviderChange(Subscription subscription, Map<String, Object> arguments) {
        if (!has(arguments, "providerId")) {
            return Mono.just(subscription);
        }
        var providerId = requireText(arguments, "providerId");
        var spec = ensureSpec(subscription);
        return requireProvider(providerId).flatMap(provider -> {
            var currentAccountId = spec.getAccountId();
            Mono<Account> accountMono = hasText(currentAccountId) ? requireAccount(currentAccountId) : Mono.empty();
            return optional(accountMono).flatMap(accountHolder -> {
                if (accountHolder.isPresent()) {
                    var account = accountHolder.get();
                    var accountProviderId =
                            account.getSpec() == null ? null : account.getSpec().getProviderId();
                    if (hasText(accountProviderId) && !accountProviderId.equals(providerId)) {
                        return Mono.error(SubscriptionMcpException.invalid("Account " + currentAccountId
                                + " belongs to provider " + accountProviderId
                                + "; update accountId together with providerId"));
                    }
                }
                spec.setProviderId(providerId);
                spec.setProvider(
                        provider.getSpec() == null ? null : provider.getSpec().getDisplayName());
                return Mono.just(subscription);
            });
        });
    }

    private Mono<Subscription> applyPlanChange(Subscription subscription, Map<String, Object> arguments) {
        if (!has(arguments, "planId")) {
            return Mono.just(subscription);
        }
        var planId = text(arguments, "planId");
        var spec = ensureSpec(subscription);
        if (planId == null) {
            spec.setPlanId(null);
            return Mono.just(subscription);
        }
        return requirePlan(planId).flatMap(plan -> {
            var planProviderId = plan.getSpec() == null ? null : plan.getSpec().getProviderId();
            if (hasText(planProviderId)
                    && hasText(spec.getProviderId())
                    && !planProviderId.equals(spec.getProviderId())) {
                return Mono.error(
                        SubscriptionMcpException.invalid("Plan " + planId + " belongs to provider " + planProviderId));
            }
            spec.setPlanId(planId);
            return Mono.just(subscription);
        });
    }

    private Mono<Subscription> applySimpleChanges(Subscription subscription, Map<String, Object> arguments) {
        var spec = ensureSpec(subscription);
        if (has(arguments, "iconImage")) {
            spec.setIconImage(text(arguments, "iconImage"));
        }
        if (has(arguments, "priority")) {
            spec.setPriority(integer(arguments, "priority"));
        }
        return Mono.just(subscription);
    }

    private Mono<Void> syncProviderText(SubscriptionSpec spec) {
        var providerId = spec.getProviderId();
        if (!hasText(providerId)) {
            return Mono.empty();
        }
        return client.fetch(Provider.class, providerId)
                .doOnNext(provider -> spec.setProvider(
                        provider.getSpec() == null ? null : provider.getSpec().getDisplayName()))
                .then();
    }

    private Mono<OffsetDateTime> resolvePeriodStart(
            OffsetDateTime explicitStart, String subscriptionId, OffsetDateTime now) {
        if (explicitStart != null) {
            return Mono.just(explicitStart);
        }
        return consoleService
                .getAppendStart(subscriptionId, null, null, null)
                .flatMap(append -> {
                    var latestEnd = append.start() == null ? null : OffsetDateTime.parse(append.start());
                    return Mono.just(latestEnd != null && latestEnd.isAfter(now) ? latestEnd : now);
                })
                .defaultIfEmpty(now);
    }

    private Mono<Transaction> createTransactionForPeriod(
            Subscription subscription,
            EntitlementPeriod period,
            String transactionName,
            Double originalAmount,
            Double actualAmount,
            String currency,
            OffsetDateTime transactionTime,
            String transactionType,
            String priceType,
            String paymentMethod,
            String paymentAccount,
            String transactionDescription) {
        var subscriptionSpec = subscription.getSpec();
        var periodSpec = period.getSpec();
        var spec = new TransactionSpec();
        spec.setName(transactionName != null ? transactionName : "订阅扣费");
        spec.setTransactionType(transactionType);
        spec.setPriceType(priceType);
        spec.setStatus("completed");
        spec.setOriginalAmount(originalAmount);
        spec.setActualAmount(actualAmount != null ? actualAmount : originalAmount);
        spec.setDiscountAmount(actualAmount != null ? originalAmount - actualAmount : null);
        spec.setCurrency(currency);
        spec.setTransactionTime(transactionTime);
        spec.setSubscriptionId(SubscriptionMcpViews.name(subscription));
        spec.setAccountId(subscriptionSpec == null ? null : subscriptionSpec.getAccountId());
        spec.setProviderId(subscriptionSpec == null ? null : subscriptionSpec.getProviderId());
        spec.setEntitlementPeriodId(SubscriptionMcpViews.name(period));
        spec.setEntitlementStart(periodSpec == null ? null : periodSpec.getStartDate());
        spec.setEntitlementEnd(periodSpec == null ? null : periodSpec.getEndDate());
        spec.setDurationType("billing_cycle");
        spec.setPaymentMethod(paymentMethod);
        spec.setPaymentAccount(paymentAccount);
        spec.setDescription(transactionDescription);
        var transaction = new Transaction();
        transaction.setMetadata(metadata("transaction-"));
        transaction.setSpec(spec);
        return client.create(transaction);
    }

    private Map<String, Object> periodResponse(
            EntitlementPeriod period, Transaction transaction, OffsetDateTime now, Map<String, String> planNames) {
        var result = new LinkedHashMap<String, Object>();
        result.put("created", true);
        result.put("period", SubscriptionMcpViews.period(period, now, planNames));
        result.put("transaction", transaction == null ? null : SubscriptionMcpViews.transaction(transaction));
        return result;
    }

    private static Map<String, String> planNames(Plan plan) {
        if (plan == null || plan.getSpec() == null || !hasText(plan.getSpec().getName())) {
            return Map.of();
        }
        var names = new LinkedHashMap<String, String>();
        names.put(SubscriptionMcpViews.name(plan), plan.getSpec().getName());
        return names;
    }

    private Mono<Map<String, String>> planNames(EntitlementPeriod period) {
        var planId = period.getSpec() == null ? null : period.getSpec().getPlanId();
        if (!hasText(planId)) {
            return Mono.just(Map.of());
        }
        return client.fetch(Plan.class, planId)
                .map(SubscriptionMcpCommandService::planNames)
                .defaultIfEmpty(Map.of());
    }

    private static PlanPrice selectPrice(Plan plan, String billingCycle) {
        if (plan == null || plan.getSpec() == null || plan.getSpec().getPrices() == null) {
            if (billingCycle != null) {
                throw SubscriptionMcpException.invalid("Plan " + SubscriptionMcpViews.name(plan) + " has no prices");
            }
            return null;
        }
        var prices =
                plan.getSpec().getPrices().stream().filter(Objects::nonNull).toList();
        if (prices.isEmpty()) {
            if (billingCycle != null) {
                throw SubscriptionMcpException.invalid("Plan " + SubscriptionMcpViews.name(plan) + " has no prices");
            }
            return null;
        }
        if (billingCycle == null) {
            return prices.get(0);
        }
        return prices.stream()
                .filter(price -> billingCycle.equalsIgnoreCase(price.getBillingCycle()))
                .findFirst()
                .orElseThrow(() -> SubscriptionMcpException.invalid(
                        "Plan " + SubscriptionMcpViews.name(plan) + " has no price for billing cycle " + billingCycle));
    }

    private static void validateAmounts(Double originalAmount, Double actualAmount) {
        if (originalAmount < 0) {
            throw SubscriptionMcpException.invalid("originalAmount must not be negative");
        }
        if (actualAmount != null && actualAmount < 0) {
            throw SubscriptionMcpException.invalid("actualAmount must not be negative");
        }
    }

    private static String requireChoice(String value, Set<String> allowed, String field) {
        if (!allowed.contains(value)) {
            throw SubscriptionMcpException.invalid(field + " must be one of "
                    + String.join(", ", allowed.stream().sorted().toList()));
        }
        return value;
    }

    private static void requireMaxLength(String value, int maxLength, String field) {
        if (value != null && value.length() > maxLength) {
            throw SubscriptionMcpException.invalid(field + " must be at most " + maxLength + " characters");
        }
    }

    private static String defaultPeriodName(Plan plan) {
        var planName =
                plan == null || plan.getSpec() == null ? null : plan.getSpec().getName();
        if (!hasText(planName)) {
            return "权益周期";
        }
        var name = planName + " 权益";
        return name.length() <= MAX_PERIOD_NAME_LENGTH ? name : name.substring(0, MAX_PERIOD_NAME_LENGTH);
    }

    private static String defaultText(String value, String defaultValue) {
        return hasText(value) ? value : defaultValue;
    }

    private static int sum(
            List<CascadeDeleteResult> results, java.util.function.ToIntFunction<CascadeDeleteResult> mapper) {
        return results.stream().mapToInt(mapper).sum();
    }

    private static SubscriptionSpec ensureSpec(Subscription subscription) {
        if (subscription.getSpec() == null) {
            subscription.setSpec(new SubscriptionSpec());
        }
        return subscription.getSpec();
    }

    private static Metadata metadata(String generateName) {
        var metadata = new Metadata();
        metadata.setGenerateName(generateName);
        return metadata;
    }

    private static <T> Mono<Optional<T>> optional(Mono<T> mono) {
        return mono.map(Optional::of).defaultIfEmpty(Optional.empty());
    }

    private Flux<EntitlementPeriod> periodsBySubscription(String subscriptionId) {
        var options = ListOptions.builder()
                .andQuery(and(isNull("metadata.deletionTimestamp"), equal("spec.subscriptionId", subscriptionId)))
                .build();
        return client.listAll(EntitlementPeriod.class, options, Sort.unsorted());
    }

    private Mono<Provider> requireProvider(String name) {
        return client.fetch(Provider.class, name)
                .switchIfEmpty(Mono.error(SubscriptionMcpException.notFound("Provider", name)));
    }

    private Mono<Account> requireAccount(String name) {
        return client.fetch(Account.class, name)
                .switchIfEmpty(Mono.error(SubscriptionMcpException.notFound("Account", name)));
    }

    private Mono<Plan> requirePlan(String name) {
        return client.fetch(Plan.class, name)
                .switchIfEmpty(Mono.error(SubscriptionMcpException.notFound("Plan", name)));
    }

    private Mono<Subscription> requireSubscription(String name) {
        return client.fetch(Subscription.class, name)
                .switchIfEmpty(Mono.error(SubscriptionMcpException.notFound("Subscription", name)));
    }

    private Mono<EntitlementPeriod> requirePeriod(String name) {
        return client.fetch(EntitlementPeriod.class, name)
                .switchIfEmpty(Mono.error(SubscriptionMcpException.notFound("EntitlementPeriod", name)));
    }

    private Mono<Transaction> requireTransaction(String name) {
        return client.fetch(Transaction.class, name)
                .switchIfEmpty(Mono.error(SubscriptionMcpException.notFound("Transaction", name)));
    }
}
