package i.firefly.subscriptions.vo;

import i.firefly.subscriptions.SubscriptionReferences;
import i.firefly.subscriptions.common.BillingCycles;
import i.firefly.subscriptions.common.Currencies;
import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.PlanPrice;
import i.firefly.subscriptions.model.PlanSpec;
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.SubscriptionSpec;
import i.firefly.subscriptions.model.Transaction;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import lombok.Builder;
import lombok.Data;
import org.springframework.util.StringUtils;

/**
 * 供主题展示的订阅记录只读视图对象。
 *
 * <p>该视图只包含可公开的展示数据：订阅图标、供应商与账户的展示信息、套餐名称、参考价格与分类，以及当前权益周期。 账户登录标识、备注、付款账户、交易编号等内部字段不会出现在视图中。
 *
 * @author firefly
 */
@Data
@Builder
public class SubscriptionVo {

    private String id;

    private String provider;

    private String providerId;

    private String accountId;

    private String planId;

    private Instant createdAt;

    private String iconImage;

    private String providerWebsite;

    private String providerIconImage;

    private String providerDescription;

    private String accountName;

    private String accountAvatarImage;

    private String planName;

    private String planDescription;

    private String categoryId;

    private String category;

    private String modelId;

    private String model;

    private List<String> benefitTypes;

    private List<String> tags;

    private String currency;

    private String currencyLabel;

    private String currencySymbol;

    private List<PlanPriceVo> prices;

    private PlanPriceVo currentPrice;

    private String renewalType;

    private String paymentType;

    private Boolean membershipTier;

    private String tierOrder;

    private EntitlementPeriodVo entitlement;

    /**
     * 将订阅记录转换为只读视图对象。
     *
     * @param subscription 订阅记录
     * @return 订阅记录视图对象
     */
    public static SubscriptionVo from(Subscription subscription) {
        return from(subscription, Map.of());
    }

    /**
     * 将订阅记录转换为只读视图对象，并解析供应商显示名称。
     *
     * @param subscription 订阅记录
     * @param providerNames 供应商资源名称与显示名称映射
     * @return 订阅记录视图对象
     */
    public static SubscriptionVo from(Subscription subscription, Map<String, String> providerNames) {
        var metadata = subscription.getMetadata();
        var spec = subscription.getSpec();
        return SubscriptionVo.builder()
                .id(metadata == null ? null : metadata.getName())
                .provider(resolveProvider(spec, providerNames))
                .providerId(spec.getProviderId())
                .accountId(spec.getAccountId())
                .planId(spec.getPlanId())
                .createdAt(metadata == null ? null : metadata.getCreationTimestamp())
                .iconImage(spec.getIconImage())
                .build();
    }

    /**
     * 将订阅记录转换为只读视图对象，并解析供应商、账户、套餐和权益周期等公开关联数据，标签使用源语言。
     *
     * @param subscription 订阅记录
     * @param references 关联资源快照，可为 {@code null}
     * @return 订阅记录视图对象
     */
    public static SubscriptionVo from(Subscription subscription, SubscriptionReferences references) {
        return from(subscription, references, null);
    }

    /**
     * 将订阅记录转换为只读视图对象，并解析供应商、账户、套餐和权益周期等公开关联数据，标签使用指定语言。
     *
     * @param subscription 订阅记录
     * @param references 关联资源快照，可为 {@code null}
     * @param locale 主题当前语言，{@code null} 表示源语言
     * @return 订阅记录视图对象
     */
    public static SubscriptionVo from(Subscription subscription, SubscriptionReferences references, Locale locale) {
        var refs = references == null ? SubscriptionReferences.empty() : references;
        var metadata = subscription.getMetadata();
        var spec = subscription.getSpec();
        var now = OffsetDateTime.now();
        var periods = metadata == null || !StringUtils.hasText(metadata.getName())
                ? List.<EntitlementPeriod>of()
                : refs.entitlementPeriods().getOrDefault(metadata.getName(), List.of());
        var currentPeriod = EntitlementPeriodVo.selectCurrent(periods, now);
        var currentPlanId = effectivePlanId(spec, currentPeriod);
        var provider = lookup(refs.providers(), spec.getProviderId());
        var account = lookup(refs.accounts(), spec.getAccountId());
        var plan = lookup(refs.plans(), currentPlanId);
        var providerSpec = provider == null ? null : provider.getSpec();
        var accountSpec = account == null ? null : account.getSpec();
        var planSpec = plan == null ? null : plan.getSpec();
        var currency = planSpec == null ? null : Currencies.normalize(planSpec.getCurrency());
        var categoryId = planSpec == null ? null : planSpec.getCategoryId();
        var modelId = planSpec == null ? null : planSpec.getModelId();
        return SubscriptionVo.builder()
                .id(metadata == null ? null : metadata.getName())
                .provider(resolveProviderName(spec, provider))
                .providerId(spec.getProviderId())
                .accountId(spec.getAccountId())
                .planId(currentPlanId)
                .createdAt(metadata == null ? null : metadata.getCreationTimestamp())
                .iconImage(spec.getIconImage())
                .providerWebsite(providerSpec == null ? null : providerSpec.getWebsite())
                .providerIconImage(providerSpec == null ? null : providerSpec.getIconImage())
                .providerDescription(providerSpec == null ? null : providerSpec.getDescription())
                .accountName(accountSpec == null ? null : accountSpec.getName())
                .accountAvatarImage(accountSpec == null ? null : accountSpec.getAvatarImage())
                .planName(planSpec == null ? null : planSpec.getName())
                .planDescription(planSpec == null ? null : planSpec.getDescription())
                .categoryId(categoryId)
                .category(resolveName(refs.categoryNames(), categoryId))
                .modelId(modelId)
                .model(resolveName(refs.modelNames(), modelId))
                .benefitTypes(
                        planSpec == null
                                ? List.of()
                                : resolveNames(planSpec.getBenefitTypes(), refs.benefitTypeNames()))
                .tags(planSpec == null ? List.of() : resolveNames(planSpec.getTags(), refs.tagNames()))
                .currency(currency)
                .currencyLabel(currency == null ? null : Currencies.label(locale, currency))
                .currencySymbol(currency == null ? null : Currencies.symbol(currency))
                .prices(resolvePrices(planSpec, locale))
                .currentPrice(resolveCurrentPrice(planSpec, currentPeriod, refs.periodTransactions(), locale))
                .renewalType(planSpec == null ? null : planSpec.getRenewalType())
                .paymentType(planSpec == null ? null : planSpec.getPaymentType())
                .membershipTier(planSpec == null ? null : planSpec.getIsMembershipTier())
                .tierOrder(planSpec == null ? null : planSpec.getTierOrder())
                .entitlement(EntitlementPeriodVo.from(currentPeriod, now, locale))
                .build();
    }

    private static String effectivePlanId(SubscriptionSpec spec, EntitlementPeriod currentPeriod) {
        if (currentPeriod != null
                && currentPeriod.getSpec() != null
                && StringUtils.hasText(currentPeriod.getSpec().getPlanId())) {
            return currentPeriod.getSpec().getPlanId();
        }
        return spec.getPlanId();
    }

    private static List<PlanPriceVo> resolvePrices(PlanSpec planSpec, Locale locale) {
        if (planSpec == null || planSpec.getPrices() == null) {
            return List.of();
        }
        return planSpec.getPrices().stream()
                .map(price -> PlanPriceVo.from(price, locale))
                .filter(Objects::nonNull)
                .toList();
    }

    /**
     * 选择当前计费周期对应的套餐参考价格。
     *
     * <p>优先用当前权益周期的开始、结束时间匹配套餐中时长一致的计费周期；无法匹配时回退套餐的第一条价格， 套餐无价格时返回 {@code null}。
     */
    private static PlanPrice selectCurrentPrice(PlanSpec planSpec, EntitlementPeriod currentPeriod) {
        if (planSpec == null || planSpec.getPrices() == null) {
            return null;
        }
        var prices = planSpec.getPrices().stream().filter(Objects::nonNull).toList();
        if (prices.isEmpty()) {
            return null;
        }
        var spec = currentPeriod == null ? null : currentPeriod.getSpec();
        if (spec != null && spec.getStartDate() != null && spec.getEndDate() != null) {
            var expectedEndDate = spec.getEndDate().toLocalDate();
            for (var price : prices) {
                var expectedEnd = BillingCycles.nextCycleEnd(
                        spec.getStartDate(),
                        price.getBillingCycle(),
                        price.getCustomInterval(),
                        price.getCustomIntervalUnit());
                if (expectedEnd != null && expectedEnd.toLocalDate().equals(expectedEndDate)) {
                    return price;
                }
            }
        }
        return prices.get(0);
    }

    /**
     * 生成当前计费周期价格视图。
     *
     * <p>计费周期取自当前权益周期匹配到的套餐价格；价格优先使用该周期关联交易的实际支付金额， 没有实际支付记录时保留套餐标准价格。
     */
    private static PlanPriceVo resolveCurrentPrice(
            PlanSpec planSpec,
            EntitlementPeriod currentPeriod,
            Map<String, List<Transaction>> periodTransactions,
            Locale locale) {
        var priceVo = PlanPriceVo.from(selectCurrentPrice(planSpec, currentPeriod), locale);
        if (priceVo == null) {
            return null;
        }
        var paidAmount = resolveActualPaidAmount(currentPeriod, periodTransactions);
        if (paidAmount != null) {
            priceVo.setStandardPrice(paidAmount);
        }
        return priceVo;
    }

    private static Double resolveActualPaidAmount(
            EntitlementPeriod period, Map<String, List<Transaction>> periodTransactions) {
        if (period == null
                || period.getMetadata() == null
                || !StringUtils.hasText(period.getMetadata().getName())
                || periodTransactions == null) {
            return null;
        }
        var transactions = periodTransactions.get(period.getMetadata().getName());
        if (transactions == null || transactions.isEmpty()) {
            return null;
        }
        return transactions.stream()
                .filter(transaction -> transaction.getSpec() != null)
                .filter(transaction -> !isRefund(transaction.getSpec().getTransactionType()))
                .filter(transaction -> transaction.getSpec().getActualAmount() != null)
                .max(Comparator.comparing(
                        transaction -> transaction.getSpec().getTransactionTime(),
                        Comparator.nullsFirst(Comparator.naturalOrder())))
                .map(transaction -> transaction.getSpec().getActualAmount())
                .orElse(null);
    }

    private static boolean isRefund(String transactionType) {
        return "refund".equals(transactionType) || "partial_refund".equals(transactionType);
    }

    private static List<String> resolveNames(List<String> ids, Map<String, String> names) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return ids.stream()
                .filter(StringUtils::hasText)
                .map(id -> resolveName(names, id))
                .toList();
    }

    private static String resolveName(Map<String, String> names, String id) {
        if (!StringUtils.hasText(id)) {
            return null;
        }
        var name = names.get(id);
        return StringUtils.hasText(name) ? name : id;
    }

    private static <T> T lookup(Map<String, T> map, String key) {
        return StringUtils.hasText(key) ? map.get(key) : null;
    }

    private static String resolveProvider(SubscriptionSpec spec, Map<String, String> providerNames) {
        if (StringUtils.hasText(spec.getProviderId())) {
            var displayName = providerNames.get(spec.getProviderId());
            if (StringUtils.hasText(displayName)) {
                return displayName;
            }
        }
        return StringUtils.hasText(spec.getProvider()) ? spec.getProvider() : spec.getProviderId();
    }

    private static String resolveProviderName(SubscriptionSpec spec, Provider provider) {
        if (provider != null
                && provider.getSpec() != null
                && StringUtils.hasText(provider.getSpec().getDisplayName())) {
            return provider.getSpec().getDisplayName();
        }
        return StringUtils.hasText(spec.getProvider()) ? spec.getProvider() : spec.getProviderId();
    }
}
