package i.firefly.subscriptions.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import i.firefly.subscriptions.endpoint.ConsoleDtos.AppendStart;
import i.firefly.subscriptions.model.Account;
import i.firefly.subscriptions.model.AccountSpec;
import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.PlanPrice;
import i.firefly.subscriptions.model.PlanSpec;
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.ProviderSpec;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.SubscriptionSpec;
import i.firefly.subscriptions.service.SubscriptionConsoleService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import reactor.core.publisher.Mono;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

class SubscriptionMcpCommandServiceTest {

    private final ReactiveExtensionClient client = mock(ReactiveExtensionClient.class);

    private final SubscriptionConsoleService consoleService = mock(SubscriptionConsoleService.class);

    private final SubscriptionMcpQueryService queryService = mock(SubscriptionMcpQueryService.class);

    private final SubscriptionMcpCommandService service =
            new SubscriptionMcpCommandService(client, consoleService, queryService);

    @Test
    void createSubscriptionCopiesProviderDisplayNameAndAccount() {
        when(client.fetch(Provider.class, "provider-1")).thenReturn(Mono.just(provider("provider-1", "视频平台")));
        when(client.fetch(Account.class, "account-1")).thenReturn(Mono.just(account("account-1", "provider-1")));
        when(client.create(any(Subscription.class))).thenAnswer(invocation -> {
            Subscription created = invocation.getArgument(0);
            created.getMetadata().setName("subscription-1");
            return Mono.just(created);
        });
        when(queryService.getSubscription("subscription-1", 0)).thenReturn(Mono.just(Map.of("name", "subscription-1")));

        var result = service.createSubscription(Map.of("providerId", "provider-1", "accountId", "account-1"))
                .block();

        assertThat(result).containsEntry("created", true);
        var captor = ArgumentCaptor.forClass(Subscription.class);
        verify(client).create(captor.capture());
        var spec = captor.getValue().getSpec();
        assertThat(spec.getProviderId()).isEqualTo("provider-1");
        assertThat(spec.getProvider()).isEqualTo("视频平台");
        assertThat(spec.getAccountId()).isEqualTo("account-1");
    }

    @Test
    void createSubscriptionRejectsAccountFromAnotherProvider() {
        when(client.fetch(Provider.class, "provider-1")).thenReturn(Mono.just(provider("provider-1", "视频平台")));
        when(client.fetch(Account.class, "account-2")).thenReturn(Mono.just(account("account-2", "provider-2")));

        assertThatThrownBy(
                        () -> service.createSubscription(Map.of("providerId", "provider-1", "accountId", "account-2"))
                                .block())
                .isInstanceOf(SubscriptionMcpException.class)
                .hasMessageContaining("belongs to provider provider-2");
    }

    @Test
    void createEntitlementPeriodDerivesEndDateFromPlanBillingCycle() {
        when(client.fetch(Subscription.class, "subscription-1")).thenReturn(Mono.just(subscription("subscription-1")));
        when(client.fetch(Plan.class, "plan-1")).thenReturn(Mono.just(plan()));
        when(consoleService.getAppendStart("subscription-1", null, null, null))
                .thenReturn(Mono.just(new AppendStart(null)));
        when(consoleService.findSubscriptionUsingPlan("account-1", "provider-1", "plan-1", "subscription-1"))
                .thenReturn(Mono.empty());
        when(client.create(any(EntitlementPeriod.class))).thenAnswer(invocation -> {
            EntitlementPeriod created = invocation.getArgument(0);
            created.getMetadata().setName("period-1");
            return Mono.just(created);
        });

        var result = service.createEntitlementPeriod(Map.of("subscriptionId", "subscription-1"))
                .block();

        assertThat(result).containsEntry("created", true);
        assertThat(result.get("transaction")).isNull();
        var captor = ArgumentCaptor.forClass(EntitlementPeriod.class);
        verify(client).create(captor.capture());
        var spec = captor.getValue().getSpec();
        assertThat(spec.getPlanId()).isEqualTo("plan-1");
        assertThat(spec.getName()).isEqualTo("会员套餐 权益");
        assertThat(spec.getEndDate()).isEqualTo(spec.getStartDate().plusMonths(1));
    }

    @Test
    void createEntitlementPeriodRejectsPlanUsedByAnotherSubscription() {
        when(client.fetch(Subscription.class, "subscription-1")).thenReturn(Mono.just(subscription("subscription-1")));
        when(client.fetch(Plan.class, "plan-1")).thenReturn(Mono.just(plan()));
        when(consoleService.findSubscriptionUsingPlan("account-1", "provider-1", "plan-1", "subscription-1"))
                .thenReturn(Mono.just(subscription("subscription-2")));

        assertThatThrownBy(() -> service.createEntitlementPeriod(Map.of("subscriptionId", "subscription-1"))
                        .block())
                .isInstanceOf(SubscriptionMcpException.class)
                .hasMessageContaining("already used by subscription subscription-2");
    }

    @Test
    void createEntitlementPeriodRequiresEndDateWithoutBillingCycle() {
        var subscription = subscription("subscription-1");
        subscription.getSpec().setPlanId(null);
        when(client.fetch(Subscription.class, "subscription-1")).thenReturn(Mono.just(subscription));
        when(consoleService.getAppendStart("subscription-1", null, null, null))
                .thenReturn(Mono.just(new AppendStart(null)));

        assertThatThrownBy(() -> service.createEntitlementPeriod(Map.of("subscriptionId", "subscription-1"))
                        .block())
                .isInstanceOf(SubscriptionMcpException.class)
                .hasMessageContaining("endDate is required");
    }

    private static Provider provider(String name, String displayName) {
        var provider = new Provider();
        provider.setMetadata(metadata(name));
        var spec = new ProviderSpec();
        spec.setDisplayName(displayName);
        provider.setSpec(spec);
        return provider;
    }

    private static Account account(String name, String providerId) {
        var account = new Account();
        account.setMetadata(metadata(name));
        var spec = new AccountSpec();
        spec.setName(name);
        spec.setProviderId(providerId);
        account.setSpec(spec);
        return account;
    }

    private static Plan plan() {
        var plan = new Plan();
        plan.setMetadata(metadata("plan-1"));
        var spec = new PlanSpec();
        spec.setName("会员套餐");
        spec.setProviderId("provider-1");
        spec.setCurrency("CNY");
        var price = new PlanPrice();
        price.setBillingCycle("monthly");
        price.setStandardPrice(25.0);
        spec.setPrices(List.of(price));
        plan.setSpec(spec);
        return plan;
    }

    private static Subscription subscription(String name) {
        var subscription = new Subscription();
        subscription.setMetadata(metadata(name));
        var spec = new SubscriptionSpec();
        spec.setProviderId("provider-1");
        spec.setAccountId("account-1");
        spec.setPlanId("plan-1");
        subscription.setSpec(spec);
        return subscription;
    }

    private static Metadata metadata(String name) {
        var metadata = new Metadata();
        metadata.setName(name);
        return metadata;
    }
}
