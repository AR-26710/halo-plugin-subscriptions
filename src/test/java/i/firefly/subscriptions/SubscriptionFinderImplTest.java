package i.firefly.subscriptions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import i.firefly.subscriptions.finders.impl.SubscriptionFinderImpl;
import i.firefly.subscriptions.model.Account;
import i.firefly.subscriptions.model.BenefitType;
import i.firefly.subscriptions.model.Category;
import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.EntitlementPeriodSpec;
import i.firefly.subscriptions.model.Model;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.PlanPrice;
import i.firefly.subscriptions.model.PlanSpec;
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.SubscriptionSpec;
import i.firefly.subscriptions.model.Tag;
import i.firefly.subscriptions.model.Transaction;
import i.firefly.subscriptions.vo.SubscriptionVo;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.SimpleLocaleContext;
import org.springframework.data.domain.Sort;
import org.springframework.web.filter.reactive.ServerWebExchangeContextFilter;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactivePresentationExtensionClient;

class SubscriptionFinderImplTest {

    private final ReactivePresentationExtensionClient client = mock(ReactivePresentationExtensionClient.class);

    private final SubscriptionFinderImpl finder = new SubscriptionFinderImpl(client);

    @Test
    void listAllOmitsSubscriptionsWithoutEntitlementPeriod() {
        var withPeriod = subscription("with-period");
        var withoutPeriod = subscription("without-period");
        stubResources(List.of(withPeriod, withoutPeriod), List.of(entitlement("with-period", "expired")));

        var result = finder.listAll().collectList().block();

        assertThat(result).isNotNull();
        assertThat(result).extracting(SubscriptionVo::getId).containsExactly("with-period");
        assertThat(result.get(0).getEntitlement().getStatus()).isEqualTo("expired");
    }

    @Test
    void listFiltersBeforePaginationAndCountsOnlyVisibleSubscriptions() {
        var subscriptions = List.of(subscription("sub-a"), subscription("sub-b"), subscription("sub-c"));
        stubResources(subscriptions, List.of(entitlement("sub-a", "active"), entitlement("sub-c", "active")));

        var firstPage = finder.list(1, 2).block();
        var secondPage = finder.list(2, 1).block();

        assertThat(firstPage).isNotNull();
        assertThat(firstPage.getTotal()).isEqualTo(2);
        assertThat(firstPage.getItems()).extracting(SubscriptionVo::getId).containsExactly("sub-a", "sub-c");
        assertThat(secondPage).isNotNull();
        assertThat(secondPage.getTotal()).isEqualTo(2);
        assertThat(secondPage.getItems()).extracting(SubscriptionVo::getId).containsExactly("sub-c");
    }

    @Test
    void getReturnsEmptyWhenSubscriptionHasNoEntitlementPeriod() {
        var withPeriod = subscription("with-period");
        var withoutPeriod = subscription("without-period");
        stubResources(List.of(), List.of(entitlement("with-period", "active")));
        when(client.fetch(Subscription.class, "with-period")).thenReturn(Mono.just(withPeriod));
        when(client.fetch(Subscription.class, "without-period")).thenReturn(Mono.just(withoutPeriod));

        assertThat(finder.get("with-period").block()).isNotNull();
        assertThat(finder.get("without-period").block()).isNull();
    }

    @Test
    void countExcludesSubscriptionsWithoutEntitlementPeriod() {
        stubResources(
                List.of(subscription("with-period"), subscription("without-period")),
                List.of(entitlement("with-period", "active")));

        assertThat(finder.count().block()).isEqualTo(1);
    }

    @Test
    void listAllLocalizesReferencePriceLabelsForRequestedLocale() {
        var subscription = subscription("with-period");
        subscription.getSpec().setPlanId("plan-standard");
        var period = entitlement("with-period", "active");
        period.getSpec().setPlanId("plan-standard");
        stubResources(List.of(subscription), List.of(period), List.of(plan()));

        var exchange = mock(ServerWebExchange.class);
        when(exchange.getLocaleContext()).thenReturn(new SimpleLocaleContext(Locale.ENGLISH));

        var result = finder.listAll()
                .contextWrite(
                        context -> context.put(ServerWebExchangeContextFilter.EXCHANGE_CONTEXT_ATTRIBUTE, exchange))
                .collectList()
                .block();

        assertThat(result).isNotNull();
        assertThat(result.get(0).getPrices()).hasSize(1);
        assertThat(result.get(0).getPrices().get(0).getBillingCycleLabel()).isEqualTo("Every 3 weeks");
        assertThat(result.get(0).getPrices().get(0).getCustomIntervalUnitLabel())
                .isEqualTo("weeks");
        assertThat(result.get(0).getCurrencyLabel()).isEqualTo("US Dollar");
    }

    private void stubResources(List<Subscription> subscriptions, List<EntitlementPeriod> periods) {
        stubResources(subscriptions, periods, List.of());
    }

    private void stubResources(List<Subscription> subscriptions, List<EntitlementPeriod> periods, List<Plan> plans) {
        when(client.listAll(eq(Subscription.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.fromIterable(subscriptions));
        when(client.listAll(eq(Provider.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
        when(client.listAll(eq(Account.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
        when(client.listAll(eq(Plan.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.fromIterable(plans));
        when(client.listAll(eq(Category.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
        when(client.listAll(eq(Model.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
        when(client.listAll(eq(BenefitType.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
        when(client.listAll(eq(Tag.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
        when(client.listAll(eq(EntitlementPeriod.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.fromIterable(periods));
        when(client.listAll(eq(Transaction.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
    }

    private static Plan plan() {
        var plan = new Plan();
        var metadata = new Metadata();
        metadata.setName("plan-standard");
        plan.setMetadata(metadata);
        var spec = new PlanSpec();
        spec.setName("Standard");
        spec.setCurrency("usd");
        var price = new PlanPrice();
        price.setBillingCycle("custom");
        price.setCustomInterval(3);
        price.setCustomIntervalUnit("week");
        price.setStandardPrice(9.99);
        spec.setPrices(List.of(price));
        plan.setSpec(spec);
        return plan;
    }

    private static Subscription subscription(String name) {
        var subscription = new Subscription();
        var metadata = new Metadata();
        metadata.setName(name);
        subscription.setMetadata(metadata);
        subscription.setSpec(new SubscriptionSpec());
        return subscription;
    }

    private static EntitlementPeriod entitlement(String subscriptionId, String status) {
        var period = new EntitlementPeriod();
        var metadata = new Metadata();
        metadata.setName(subscriptionId + "-period");
        period.setMetadata(metadata);
        var spec = new EntitlementPeriodSpec();
        spec.setSubscriptionId(subscriptionId);
        spec.setStatus(status);
        period.setSpec(spec);
        return period;
    }
}
