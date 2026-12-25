package i.firefly.subscriptions.mcp;

import static org.springframework.util.StringUtils.hasText;

import i.firefly.subscriptions.common.Currencies;
import i.firefly.subscriptions.common.LocalTimes;
import i.firefly.subscriptions.model.Account;
import i.firefly.subscriptions.model.BenefitType;
import i.firefly.subscriptions.model.Category;
import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.EntitlementPeriodSpec;
import i.firefly.subscriptions.model.Model;
import i.firefly.subscriptions.model.PaymentMethod;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.PlanPrice;
import i.firefly.subscriptions.model.PlanSpec;
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.SubscriptionSpec;
import i.firefly.subscriptions.model.Tag;
import i.firefly.subscriptions.model.Transaction;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import run.halo.app.extension.Extension;

/**
 * MCP 工具返回的 JSON 视图。
 *
 * <p>只挑选调用方需要的字段，避免把 Halo 扩展资源的 apiVersion、kind 等协议细节暴露给模型，同时保证时间字段以 ISO-8601 字符串输出。
 */
final class SubscriptionMcpViews {

    private static final String STATUS_ACTIVE = "active";

    private static final String STATUS_PENDING = "pending";

    private static final String STATUS_EXPIRED = "expired";

    private static final String STATUS_REVOKED = "revoked";

    private static final String STATUS_PAUSED = "paused";

    private SubscriptionMcpViews() {}

    static Map<String, Object> subscription(
            Subscription subscription, Catalog catalog, List<EntitlementPeriod> periods, OffsetDateTime now) {
        var metadata = subscription.getMetadata();
        var spec = subscription.getSpec();
        var current = currentPeriod(periods, now);
        var planId = effectivePlanId(spec, current);
        var plan = lookup(catalog.plans(), planId);
        var planSpec = plan == null ? null : plan.getSpec();
        var provider = spec == null ? null : lookup(catalog.providers(), spec.getProviderId());
        var account = spec == null ? null : lookup(catalog.accounts(), spec.getAccountId());
        var item = new LinkedHashMap<String, Object>();
        item.put("name", name(subscription));
        item.put("providerId", spec == null ? null : spec.getProviderId());
        item.put("providerName", providerName(provider, spec));
        item.put("accountId", spec == null ? null : spec.getAccountId());
        item.put(
                "accountName",
                account == null || account.getSpec() == null
                        ? null
                        : account.getSpec().getName());
        item.put("planId", planId);
        item.put("planName", planSpec == null ? null : planSpec.getName());
        item.put("iconImage", spec == null ? null : spec.getIconImage());
        item.put("priority", spec == null ? null : spec.getPriority());
        item.put("autoCreated", spec == null ? null : spec.getAutoCreated());
        item.put("currency", planSpec == null ? null : Currencies.normalize(planSpec.getCurrency()));
        item.put("renewalType", planSpec == null ? null : planSpec.getRenewalType());
        item.put("paymentType", planSpec == null ? null : planSpec.getPaymentType());
        item.put("category", planSpec == null ? null : lookup(catalog.categoryNames(), planSpec.getCategoryId()));
        item.put("model", planSpec == null ? null : lookup(catalog.modelNames(), planSpec.getModelId()));
        item.put("tags", planSpec == null ? null : resolveNames(planSpec.getTags(), catalog.tagNames()));
        item.put("createdAt", timestamp(metadata == null ? null : metadata.getCreationTimestamp()));
        item.put("entitlement", current == null ? null : period(current, now, catalog.planNames()));
        return item;
    }

    static Map<String, Object> period(EntitlementPeriod period, OffsetDateTime now, Map<String, String> planNames) {
        var metadata = period.getMetadata();
        var spec = period.getSpec();
        var item = new LinkedHashMap<String, Object>();
        item.put("name", name(period));
        if (spec == null) {
            return item;
        }
        item.put("title", spec.getName());
        item.put("subscriptionId", spec.getSubscriptionId());
        item.put("parentPeriodId", spec.getParentPeriodId());
        item.put("transactionId", spec.getTransactionId());
        item.put("accountId", spec.getAccountId());
        item.put("providerId", spec.getProviderId());
        item.put("planId", spec.getPlanId());
        item.put("planName", lookup(planNames, spec.getPlanId()));
        item.put("periodType", spec.getPeriodType());
        item.put("status", spec.getStatus());
        item.put("effectiveStatus", effectiveStatus(spec, now));
        item.put("source", spec.getSource());
        item.put("autoRenew", spec.getAutoRenew());
        item.put("included", hasText(spec.getParentPeriodId()));
        item.put("startDate", offset(spec.getStartDate()));
        item.put("endDate", offset(spec.getEndDate()));
        item.put("nextBillingDate", offset(spec.getNextBillingDate()));
        item.put("estimatedNextBillingAmount", spec.getEstimatedNextBillingAmount());
        item.put("estimatedNextBillingCurrency", spec.getEstimatedNextBillingCurrency());
        item.put("membershipTier", spec.getMembershipTier());
        item.put("description", spec.getDescription());
        item.put("createdAt", timestamp(metadata == null ? null : metadata.getCreationTimestamp()));
        return item;
    }

    static Map<String, Object> transaction(Transaction transaction) {
        var metadata = transaction.getMetadata();
        var spec = transaction.getSpec();
        var item = new LinkedHashMap<String, Object>();
        item.put("name", name(transaction));
        if (spec == null) {
            return item;
        }
        item.put("title", spec.getName());
        item.put("subscriptionId", spec.getSubscriptionId());
        item.put("accountId", spec.getAccountId());
        item.put("providerId", spec.getProviderId());
        item.put("entitlementPeriodId", spec.getEntitlementPeriodId());
        item.put("transactionType", spec.getTransactionType());
        item.put("priceType", spec.getPriceType());
        item.put("status", spec.getStatus());
        item.put("originalAmount", spec.getOriginalAmount());
        item.put("actualAmount", spec.getActualAmount());
        item.put("discountAmount", spec.getDiscountAmount());
        item.put("currency", Currencies.normalize(spec.getCurrency()));
        item.put("discountDescription", spec.getDiscountDescription());
        item.put("transactionTime", offset(spec.getTransactionTime()));
        item.put("entitlementStart", offset(spec.getEntitlementStart()));
        item.put("entitlementEnd", offset(spec.getEntitlementEnd()));
        item.put("durationType", spec.getDurationType());
        item.put("fixedDays", spec.getFixedDays());
        item.put("paymentMethod", spec.getPaymentMethod());
        item.put("paymentAccount", spec.getPaymentAccount());
        item.put("transactionReference", spec.getTransactionReference());
        item.put("externalTransactionId", spec.getExternalTransactionId());
        item.put("description", spec.getDescription());
        item.put("createdAt", timestamp(metadata == null ? null : metadata.getCreationTimestamp()));
        return item;
    }

    static Map<String, Object> provider(Provider provider) {
        var spec = provider.getSpec();
        var item = new LinkedHashMap<String, Object>();
        item.put("name", name(provider));
        item.put("displayName", spec == null ? null : spec.getDisplayName());
        item.put("website", spec == null ? null : spec.getWebsite());
        item.put("iconImage", spec == null ? null : spec.getIconImage());
        item.put("description", spec == null ? null : spec.getDescription());
        return item;
    }

    static Map<String, Object> account(Account account) {
        var spec = account.getSpec();
        var item = new LinkedHashMap<String, Object>();
        item.put("name", name(account));
        if (spec == null) {
            return item;
        }
        item.put("title", spec.getName());
        item.put("providerId", spec.getProviderId());
        item.put("accountIdentifier", spec.getAccountIdentifier());
        item.put("avatarImage", spec.getAvatarImage());
        item.put("profileUrl", spec.getProfileUrl());
        item.put("description", spec.getDescription());
        item.put("defaultPaymentMethod", spec.getDefaultPaymentMethod());
        item.put("defaultPaymentAccount", spec.getDefaultPaymentAccount());
        item.put("defaultCurrency", Currencies.normalize(spec.getDefaultCurrency()));
        item.put("tags", spec.getTags());
        return item;
    }

    static Map<String, Object> plan(Plan plan) {
        var spec = plan.getSpec();
        var item = new LinkedHashMap<String, Object>();
        item.put("planId", name(plan));
        item.put("planName", spec == null ? null : spec.getName());
        if (spec == null) {
            return item;
        }
        item.put("providerId", spec.getProviderId());
        item.put("categoryId", spec.getCategoryId());
        item.put("modelId", spec.getModelId());
        item.put("description", spec.getDescription());
        item.put("currency", Currencies.normalize(spec.getCurrency()));
        item.put("renewalType", spec.getRenewalType());
        item.put("paymentType", spec.getPaymentType());
        item.put("membershipTier", spec.getIsMembershipTier());
        item.put("tierOrder", spec.getTierOrder());
        item.put("active", spec.getIsActive());
        item.put("benefitTypes", spec.getBenefitTypes());
        item.put("tags", spec.getTags());
        item.put("includedPlanIds", spec.getIncludedPlanIds());
        item.put("effectiveStartDate", spec.getEffectiveStartDate());
        item.put("effectiveEndDate", spec.getEffectiveEndDate());
        item.put("prices", prices(spec));
        return item;
    }

    static Map<String, Object> category(Category category) {
        var spec = category.getSpec();
        var item = new LinkedHashMap<String, Object>();
        item.put("name", name(category));
        item.put("id", spec == null ? null : spec.getId());
        item.put("title", spec == null ? null : spec.getDisplayName());
        item.put("description", spec == null ? null : spec.getDescription());
        item.put("iconImage", spec == null ? null : spec.getIconImage());
        item.put("hidden", spec == null ? null : spec.getHidden());
        return item;
    }

    static Map<String, Object> model(Model model) {
        var spec = model.getSpec();
        var item = new LinkedHashMap<String, Object>();
        item.put("name", name(model));
        item.put("id", spec == null ? null : spec.getId());
        item.put("title", spec == null ? null : spec.getDisplayName());
        item.put("description", spec == null ? null : spec.getDescription());
        item.put("iconImage", spec == null ? null : spec.getIconImage());
        item.put("hidden", spec == null ? null : spec.getHidden());
        return item;
    }

    static Map<String, Object> benefitType(BenefitType benefitType) {
        var spec = benefitType.getSpec();
        var item = new LinkedHashMap<String, Object>();
        item.put("name", name(benefitType));
        item.put("id", spec == null ? null : spec.getId());
        item.put("title", spec == null ? null : spec.getDisplayName());
        item.put("description", spec == null ? null : spec.getDescription());
        item.put("hidden", spec == null ? null : spec.getHidden());
        return item;
    }

    static Map<String, Object> paymentMethod(PaymentMethod paymentMethod) {
        var spec = paymentMethod.getSpec();
        var item = new LinkedHashMap<String, Object>();
        item.put("name", name(paymentMethod));
        item.put("id", spec == null ? null : spec.getId());
        item.put("title", spec == null ? null : spec.getName());
        item.put("iconImage", spec == null ? null : spec.getIconImage());
        item.put("description", spec == null ? null : spec.getDescription());
        return item;
    }

    static Map<String, Object> tag(Tag tag) {
        var spec = tag.getSpec();
        var item = new LinkedHashMap<String, Object>();
        item.put("name", name(tag));
        item.put("id", spec == null ? null : spec.getId());
        item.put("title", spec == null ? null : spec.getName());
        return item;
    }

    static Map<String, Object> page(long total, int page, int size, List<Map<String, Object>> items) {
        var result = new LinkedHashMap<String, Object>();
        result.put("page", page);
        result.put("size", size);
        result.put("total", total);
        result.put("items", items);
        return result;
    }

    static EntitlementPeriod currentPeriod(List<EntitlementPeriod> periods, OffsetDateTime now) {
        if (periods == null || periods.isEmpty()) {
            return null;
        }
        var order = Comparator.comparingInt((EntitlementPeriod period) -> rank(period, now))
                .thenComparing(
                        period -> period.getSpec().getStartDate(), Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(
                        period -> period.getSpec().getEndDate(), Comparator.nullsFirst(Comparator.naturalOrder()));
        return periods.stream()
                .filter(period -> period != null && period.getSpec() != null)
                .max(order)
                .orElse(null);
    }

    static String effectivePlanId(SubscriptionSpec spec, EntitlementPeriod current) {
        if (current != null
                && current.getSpec() != null
                && hasText(current.getSpec().getPlanId())) {
            return current.getSpec().getPlanId();
        }
        return spec == null ? null : spec.getPlanId();
    }

    static String effectiveStatus(EntitlementPeriodSpec spec, OffsetDateTime now) {
        if (spec == null) {
            return null;
        }
        var status = spec.getStatus();
        if (STATUS_REVOKED.equals(status)) {
            return status;
        }
        if (spec.getStartDate() != null && now.isBefore(spec.getStartDate())) {
            return STATUS_PENDING;
        }
        if (spec.getEndDate() != null && now.isAfter(spec.getEndDate())) {
            return STATUS_EXPIRED;
        }
        return status;
    }

    static String name(Extension extension) {
        var metadata = extension == null ? null : extension.getMetadata();
        return metadata == null ? null : metadata.getName();
    }

    static String offset(OffsetDateTime value) {
        return value == null ? null : LocalTimes.local(value).toString();
    }

    static String timestamp(Instant value) {
        return value == null ? null : LocalTimes.local(value).toString();
    }

    static <T> T lookup(Map<String, T> values, String key) {
        return hasText(key) ? values.get(key) : null;
    }

    private static int rank(EntitlementPeriod period, OffsetDateTime now) {
        var status = effectiveStatus(period.getSpec(), now);
        if (STATUS_ACTIVE.equals(status) || STATUS_PAUSED.equals(status)) {
            return 2;
        }
        return STATUS_PENDING.equals(status) ? 1 : 0;
    }

    private static String providerName(Provider provider, SubscriptionSpec spec) {
        if (provider != null
                && provider.getSpec() != null
                && hasText(provider.getSpec().getDisplayName())) {
            return provider.getSpec().getDisplayName();
        }
        if (spec == null) {
            return null;
        }
        return hasText(spec.getProvider()) ? spec.getProvider() : spec.getProviderId();
    }

    private static List<Map<String, Object>> prices(PlanSpec spec) {
        if (spec.getPrices() == null) {
            return List.of();
        }
        return spec.getPrices().stream()
                .filter(Objects::nonNull)
                .map(SubscriptionMcpViews::price)
                .toList();
    }

    private static Map<String, Object> price(PlanPrice price) {
        var item = new LinkedHashMap<String, Object>();
        item.put("billingCycle", price.getBillingCycle());
        item.put("customInterval", price.getCustomInterval());
        item.put("customIntervalUnit", price.getCustomIntervalUnit());
        item.put("standardPrice", price.getStandardPrice());
        return item;
    }

    private static List<String> resolveNames(List<String> ids, Map<String, String> names) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return ids.stream()
                .filter(id -> hasText(id))
                .map(id -> names.getOrDefault(id, id))
                .toList();
    }

    /** 订阅工具在一次请求内复用的关联资源快照。 */
    record Catalog(
            Map<String, Provider> providers,
            Map<String, Account> accounts,
            Map<String, Plan> plans,
            Map<String, String> planNames,
            Map<String, String> categoryNames,
            Map<String, String> modelNames,
            Map<String, String> tagNames) {}
}
