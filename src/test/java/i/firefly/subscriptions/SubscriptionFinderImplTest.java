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
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.SubscriptionSpec;
import i.firefly.subscriptions.model.Tag;
import i.firefly.subscriptions.model.Transaction;
import i.firefly.subscriptions.vo.SubscriptionVo;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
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

    private void stubResources(List<Subscription> subscriptions, List<EntitlementPeriod> periods) {
        when(client.listAll(eq(Subscription.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.fromIterable(subscriptions));
        when(client.listAll(eq(Provider.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
        when(client.listAll(eq(Account.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
        when(client.listAll(eq(Plan.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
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
