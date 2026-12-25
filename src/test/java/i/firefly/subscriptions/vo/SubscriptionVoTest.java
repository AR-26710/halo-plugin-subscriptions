package i.firefly.subscriptions.vo;

import static org.assertj.core.api.Assertions.assertThat;

import i.firefly.subscriptions.SubscriptionReferences;
import i.firefly.subscriptions.model.Account;
import i.firefly.subscriptions.model.AccountSpec;
import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.EntitlementPeriodSpec;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.PlanPrice;
import i.firefly.subscriptions.model.PlanSpec;
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.ProviderSpec;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.SubscriptionSpec;
import i.firefly.subscriptions.model.Transaction;
import i.firefly.subscriptions.model.TransactionSpec;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import run.halo.app.extension.Metadata;

class SubscriptionVoTest {

    @Test
    void fromCopiesIndependentFields() {
        var createdAt = Instant.parse("2026-01-02T03:04:05Z");
        var metadata = new Metadata();
        metadata.setName("netflix-standard");
        metadata.setCreationTimestamp(createdAt);

        var spec = new SubscriptionSpec();
        spec.setProvider("Netflix");
        spec.setProviderId("provider-netflix");
        spec.setAccountId("account-family");
        spec.setPlanId("plan-standard");

        var subscription = new Subscription();
        subscription.setMetadata(metadata);
        subscription.setSpec(spec);

        var vo = SubscriptionVo.from(subscription);

        assertThat(vo.getId()).isEqualTo("netflix-standard");
        assertThat(vo.getProvider()).isEqualTo("Netflix");
        assertThat(vo.getProviderId()).isEqualTo("provider-netflix");
        assertThat(vo.getAccountId()).isEqualTo("account-family");
        assertThat(vo.getPlanId()).isEqualTo("plan-standard");
        assertThat(vo.getCreatedAt()).isEqualTo(createdAt);
    }

    @Test
    void fromHandlesMissingMetadataAndEmptyFields() {
        var spec = new SubscriptionSpec();

        var subscription = new Subscription();
        subscription.setSpec(spec);

        var vo = SubscriptionVo.from(subscription);

        assertThat(vo.getId()).isNull();
        assertThat(vo.getCreatedAt()).isNull();
        assertThat(vo.getProvider()).isNull();
        assertThat(vo.getProviderId()).isNull();
        assertThat(vo.getAccountId()).isNull();
        assertThat(vo.getPlanId()).isNull();
    }

    @Test
    void fromResolvesProviderNameAndKeepsLegacyFallbacks() {
        var spec = new SubscriptionSpec();
        spec.setProvider("旧供应商名称");
        spec.setProviderId("provider-netflix");
        var subscription = new Subscription();
        subscription.setSpec(spec);

        var resolved = SubscriptionVo.from(subscription, Map.of("provider-netflix", "Netflix"));
        var legacy = SubscriptionVo.from(subscription);

        assertThat(resolved.getProvider()).isEqualTo("Netflix");
        assertThat(resolved.getProviderId()).isEqualTo("provider-netflix");
        assertThat(legacy.getProvider()).isEqualTo("旧供应商名称");

        spec.setProvider(null);
        assertThat(SubscriptionVo.from(subscription).getProvider()).isEqualTo("provider-netflix");
    }

    @Test
    void fromResolvesPublicReferencesAndCurrentEntitlement() {
        var subscription = new Subscription();
        subscription.setMetadata(metadata("sub-netflix", Instant.parse("2026-01-02T03:04:05Z")));
        var spec = new SubscriptionSpec();
        spec.setProviderId("provider-netflix");
        spec.setAccountId("account-family");
        spec.setPlanId("plan-old");
        spec.setIconImage("https://example.com/icon.png");
        subscription.setSpec(spec);

        var provider = new Provider();
        provider.setMetadata(metadata("provider-netflix", null));
        var providerSpec = new ProviderSpec();
        providerSpec.setDisplayName("Netflix");
        providerSpec.setWebsite("https://www.netflix.com");
        providerSpec.setIconImage("https://example.com/netflix.png");
        providerSpec.setDescription("流媒体服务");
        provider.setSpec(providerSpec);

        var account = new Account();
        account.setMetadata(metadata("account-family", null));
        var accountSpec = new AccountSpec();
        accountSpec.setName("家庭账户");
        accountSpec.setAccountIdentifier("private@example.com");
        accountSpec.setAvatarImage("https://example.com/avatar.png");
        account.setSpec(accountSpec);

        var plan = new Plan();
        plan.setMetadata(metadata("plan-standard", null));
        var planSpec = new PlanSpec();
        planSpec.setName("标准套餐");
        planSpec.setDescription("支持两台设备");
        planSpec.setCategoryId("media");
        planSpec.setModelId("recurring_subscription");
        planSpec.setBenefitTypes(List.of("content_access", "unknown_benefit"));
        planSpec.setTags(List.of("tag_4k"));
        planSpec.setCurrency("USD");
        planSpec.setPrices(List.of(price("monthly", null, null, 9.99), price("yearly", null, null, 99.99)));
        planSpec.setRenewalType("auto_renew");
        planSpec.setPaymentType("fixed");
        planSpec.setIsMembershipTier(true);
        planSpec.setTierOrder("1");
        plan.setSpec(planSpec);

        var expired = entitlement("sub-netflix", "plan-old", "active");
        expired.getSpec().setStartDate(OffsetDateTime.parse("2024-01-01T00:00:00Z"));
        expired.getSpec().setEndDate(OffsetDateTime.parse("2024-02-01T00:00:00Z"));

        var current = entitlement("sub-netflix", "plan-standard", "active");
        current.getSpec().setStartDate(OffsetDateTime.parse("2000-01-01T00:00:00Z"));
        current.getSpec().setEndDate(OffsetDateTime.parse("2099-01-01T00:00:00Z"));
        current.getSpec().setAutoRenew(true);
        current.getSpec().setNextBillingDate(OffsetDateTime.parse("2026-06-01T00:00:00Z"));
        current.getSpec().setEstimatedNextBillingAmount(9.99);
        current.getSpec().setEstimatedNextBillingCurrency("USD");
        current.getSpec().setMembershipTier("gold");

        var references = new SubscriptionReferences(
                Map.of("provider-netflix", provider),
                Map.of("account-family", account),
                Map.of("plan-standard", plan),
                Map.of("media", "影音"),
                Map.of("recurring_subscription", "周期性订阅"),
                Map.of("content_access", "内容访问"),
                Map.of("tag_4k", "4K"),
                Map.of("sub-netflix", List.of(expired, current)),
                Map.of());

        var vo = SubscriptionVo.from(subscription, references);

        assertThat(vo.getProvider()).isEqualTo("Netflix");
        assertThat(vo.getProviderWebsite()).isEqualTo("https://www.netflix.com");
        assertThat(vo.getProviderDescription()).isEqualTo("流媒体服务");
        assertThat(vo.getAccountName()).isEqualTo("家庭账户");
        assertThat(vo.getIconImage()).isEqualTo("https://example.com/icon.png");
        assertThat(vo.getProviderIconImage()).isEqualTo("https://example.com/netflix.png");
        assertThat(vo.getAccountAvatarImage()).isEqualTo("https://example.com/avatar.png");
        assertThat(vo.getPlanId()).isEqualTo("plan-standard");
        assertThat(vo.getPlanName()).isEqualTo("标准套餐");
        assertThat(vo.getCategory()).isEqualTo("影音");
        assertThat(vo.getModel()).isEqualTo("周期性订阅");
        assertThat(vo.getBenefitTypes()).containsExactly("内容访问", "unknown_benefit");
        assertThat(vo.getTags()).containsExactly("4K");
        assertThat(vo.getCurrency()).isEqualTo("USD");
        assertThat(vo.getCurrencyLabel()).isEqualTo("美元");
        assertThat(vo.getCurrencySymbol()).isEqualTo("$");
        assertThat(vo.getPrices()).hasSize(2);
        assertThat(vo.getPrices().get(0).getBillingCycleLabel()).isEqualTo("每月");
        assertThat(vo.getPrices().get(1).getBillingCycleLabel()).isEqualTo("每年");
        assertThat(vo.getCurrentPrice()).isNotNull();
        assertThat(vo.getCurrentPrice().getBillingCycle()).isEqualTo("monthly");
        assertThat(vo.getCurrentPrice().getStandardPrice()).isEqualTo(9.99);
        assertThat(vo.getRenewalType()).isEqualTo("auto_renew");
        assertThat(vo.getPaymentType()).isEqualTo("fixed");
        assertThat(vo.getMembershipTier()).isTrue();
        assertThat(vo.getTierOrder()).isEqualTo("1");
        assertThat(vo.getEntitlement()).isNotNull();
        assertThat(vo.getEntitlement().getId()).isEqualTo("sub-netflix-period");
        assertThat(vo.getEntitlement().getStatus()).isEqualTo("active");
        assertThat(vo.getEntitlement().getIncluded()).isFalse();
        assertThat(vo.getEntitlement().getNextBillingDate().toInstant())
                .isEqualTo(Instant.parse("2026-06-01T00:00:00Z"));
        assertThat(vo.getEntitlement().getEstimatedNextBillingAmount()).isEqualTo(9.99);
        assertThat(vo.getEntitlement().getEstimatedNextBillingCurrencyLabel()).isEqualTo("美元");

        var english = SubscriptionVo.from(subscription, references, Locale.ENGLISH);
        assertThat(english.getCurrencyLabel()).isEqualTo("US Dollar");
        assertThat(english.getPrices().get(0).getBillingCycleLabel()).isEqualTo("Monthly");
        assertThat(english.getPrices().get(1).getBillingCycleLabel()).isEqualTo("Yearly");
        assertThat(english.getCurrentPrice().getBillingCycleLabel()).isEqualTo("Monthly");
        assertThat(english.getEntitlement().getEstimatedNextBillingCurrencyLabel())
                .isEqualTo("US Dollar");
    }

    @Test
    void fromFallsBackWhenReferencesMissing() {
        var subscription = new Subscription();
        subscription.setMetadata(metadata("sub-custom", null));
        var spec = new SubscriptionSpec();
        spec.setProvider("旧供应商");
        subscription.setSpec(spec);

        var vo = SubscriptionVo.from(subscription, SubscriptionReferences.empty());

        assertThat(vo.getProvider()).isEqualTo("旧供应商");
        assertThat(vo.getAccountName()).isNull();
        assertThat(vo.getPlanName()).isNull();
        assertThat(vo.getCategory()).isNull();
        assertThat(vo.getBenefitTypes()).isEmpty();
        assertThat(vo.getTags()).isEmpty();
        assertThat(vo.getPrices()).isEmpty();
        assertThat(vo.getEntitlement()).isNull();
    }

    @Test
    void currentPriceMatchesEntitlementPeriodDuration() {
        var subscription = new Subscription();
        subscription.setMetadata(metadata("sub-netflix", null));
        var spec = new SubscriptionSpec();
        spec.setPlanId("plan-standard");
        subscription.setSpec(spec);

        var plan = new Plan();
        plan.setMetadata(metadata("plan-standard", null));
        var planSpec = new PlanSpec();
        planSpec.setName("标准套餐");
        planSpec.setPrices(List.of(price("monthly", null, null, 9.99), price("yearly", null, null, 99.99)));
        plan.setSpec(planSpec);

        var current = entitlement("sub-netflix", "plan-standard", "active");
        current.getSpec().setStartDate(OffsetDateTime.parse("2026-01-01T00:00:00Z"));
        current.getSpec().setEndDate(OffsetDateTime.parse("2027-01-01T00:00:00Z"));

        var references = new SubscriptionReferences(
                Map.of(),
                Map.of(),
                Map.of("plan-standard", plan),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of("sub-netflix", List.of(current)),
                Map.of());

        var vo = SubscriptionVo.from(subscription, references);

        assertThat(vo.getCurrentPrice()).isNotNull();
        assertThat(vo.getCurrentPrice().getBillingCycle()).isEqualTo("yearly");
        assertThat(vo.getCurrentPrice().getStandardPrice()).isEqualTo(99.99);
    }

    @Test
    void currentPricePrefersActualPaidAmount() {
        var subscription = new Subscription();
        subscription.setMetadata(metadata("sub-netflix", null));
        var spec = new SubscriptionSpec();
        spec.setPlanId("plan-standard");
        subscription.setSpec(spec);

        var plan = new Plan();
        plan.setMetadata(metadata("plan-standard", null));
        var planSpec = new PlanSpec();
        planSpec.setName("标准套餐");
        planSpec.setPrices(List.of(price("monthly", null, null, 9.99), price("yearly", null, null, 99.99)));
        plan.setSpec(planSpec);

        var current = entitlement("sub-netflix", "plan-standard", "active");
        current.getSpec().setStartDate(OffsetDateTime.parse("2026-01-01T00:00:00Z"));
        current.getSpec().setEndDate(OffsetDateTime.parse("2027-01-01T00:00:00Z"));
        var periodName = current.getMetadata().getName();

        var charge = transaction(periodName, "charge", 88.88, "2026-01-01T00:00:00Z");
        var refund = transaction(periodName, "refund", -8.88, "2026-02-01T00:00:00Z");

        var references = new SubscriptionReferences(
                Map.of(),
                Map.of(),
                Map.of("plan-standard", plan),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of("sub-netflix", List.of(current)),
                Map.of(periodName, List.of(charge, refund)));

        var vo = SubscriptionVo.from(subscription, references);

        assertThat(vo.getCurrentPrice()).isNotNull();
        assertThat(vo.getCurrentPrice().getBillingCycle()).isEqualTo("yearly");
        assertThat(vo.getCurrentPrice().getStandardPrice()).isEqualTo(88.88);
    }

    @Test
    void currentPriceFallsBackToStandardPriceWithoutTransaction() {
        var subscription = new Subscription();
        subscription.setMetadata(metadata("sub-netflix", null));
        var spec = new SubscriptionSpec();
        spec.setPlanId("plan-standard");
        subscription.setSpec(spec);

        var plan = new Plan();
        plan.setMetadata(metadata("plan-standard", null));
        var planSpec = new PlanSpec();
        planSpec.setName("标准套餐");
        planSpec.setPrices(List.of(price("monthly", null, null, 9.99), price("yearly", null, null, 99.99)));
        plan.setSpec(planSpec);

        var current = entitlement("sub-netflix", "plan-standard", "active");
        current.getSpec().setStartDate(OffsetDateTime.parse("2026-01-01T00:00:00Z"));
        current.getSpec().setEndDate(OffsetDateTime.parse("2027-01-01T00:00:00Z"));

        var references = new SubscriptionReferences(
                Map.of(),
                Map.of(),
                Map.of("plan-standard", plan),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of("sub-netflix", List.of(current)),
                Map.of());

        var vo = SubscriptionVo.from(subscription, references);

        assertThat(vo.getCurrentPrice()).isNotNull();
        assertThat(vo.getCurrentPrice().getBillingCycle()).isEqualTo("yearly");
        assertThat(vo.getCurrentPrice().getStandardPrice()).isEqualTo(99.99);
    }

    @Test
    void entitlementMarksIncludedPeriod() {
        var subscription = new Subscription();
        subscription.setMetadata(metadata("sub-svip", null));
        var spec = new SubscriptionSpec();
        spec.setPlanId("plan-svip");
        spec.setAutoCreated(true);
        subscription.setSpec(spec);

        var included = entitlement("sub-svip", "plan-svip", "active");
        included.getSpec().setParentPeriodId("main-period");

        var references = new SubscriptionReferences(
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of(),
                Map.of("sub-svip", List.of(included)),
                Map.of());

        var vo = SubscriptionVo.from(subscription, references);

        assertThat(vo.getEntitlement()).isNotNull();
        assertThat(vo.getEntitlement().getIncluded()).isTrue();
    }

    @Test
    void entitlementStatusFollowsValidPeriod() {
        var now = OffsetDateTime.parse("2026-06-01T00:00:00Z");
        var pending = new EntitlementPeriodSpec();
        pending.setStatus("active");
        pending.setStartDate(now.plusDays(1));

        var expired = new EntitlementPeriodSpec();
        expired.setStatus("active");
        expired.setEndDate(now.minusDays(1));

        var revoked = new EntitlementPeriodSpec();
        revoked.setStatus("revoked");

        var active = new EntitlementPeriodSpec();
        active.setStatus("active");
        active.setStartDate(now.minusDays(1));
        active.setEndDate(now.plusDays(1));

        assertThat(EntitlementPeriodVo.effectiveStatus(pending, now)).isEqualTo("pending");
        assertThat(EntitlementPeriodVo.effectiveStatus(expired, now)).isEqualTo("expired");
        assertThat(EntitlementPeriodVo.effectiveStatus(revoked, now)).isEqualTo("revoked");
        assertThat(EntitlementPeriodVo.effectiveStatus(active, now)).isEqualTo("active");
    }

    private static Metadata metadata(String name, Instant creationTimestamp) {
        var metadata = new Metadata();
        metadata.setName(name);
        metadata.setCreationTimestamp(creationTimestamp);
        return metadata;
    }

    private static PlanPrice price(
            String billingCycle, Integer customInterval, String customIntervalUnit, double standardPrice) {
        var price = new PlanPrice();
        price.setBillingCycle(billingCycle);
        price.setCustomInterval(customInterval);
        price.setCustomIntervalUnit(customIntervalUnit);
        price.setStandardPrice(standardPrice);
        return price;
    }

    private static EntitlementPeriod entitlement(String subscriptionId, String planId, String status) {
        var period = new EntitlementPeriod();
        period.setMetadata(metadata("sub-netflix-period", null));
        var spec = new EntitlementPeriodSpec();
        spec.setName("当前权益");
        spec.setSubscriptionId(subscriptionId);
        spec.setPlanId(planId);
        spec.setStatus(status);
        period.setSpec(spec);
        return period;
    }

    private static Transaction transaction(
            String periodName, String transactionType, Double actualAmount, String transactionTime) {
        var transaction = new Transaction();
        transaction.setMetadata(metadata("transaction-" + transactionType, null));
        var spec = new TransactionSpec();
        spec.setName("交易");
        spec.setTransactionType(transactionType);
        spec.setActualAmount(actualAmount);
        spec.setEntitlementPeriodId(periodName);
        spec.setTransactionTime(OffsetDateTime.parse(transactionTime));
        spec.setStatus("completed");
        transaction.setSpec(spec);
        return transaction;
    }
}
