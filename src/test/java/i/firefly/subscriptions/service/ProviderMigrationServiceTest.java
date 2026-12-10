package i.firefly.subscriptions.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.SubscriptionSpec;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

@ExtendWith(MockitoExtension.class)
class ProviderMigrationServiceTest {

    @Mock
    ReactiveExtensionClient client;

    ProviderMigrationService migrationService;

    @BeforeEach
    void setUp() {
        migrationService = new ProviderMigrationService(client);
    }

    @Test
    void groupsSameNamesSkipsLinkedAndBlankValuesAndIsIdempotent() {
        var first = subscription("first", " Netflix ");
        var second = subscription("second", "Netflix");
        var linked = subscription("linked", "Already linked");
        linked.getSpec().setProviderId("existing-provider");
        var blank = subscription("blank", "  ");
        var providerName = ProviderMigrationService.legacyProviderName("Netflix");

        when(client.listAll(eq(Subscription.class), any(ListOptions.class), any(Sort.class)))
                .thenAnswer(invocation -> Flux.just(first, second, linked, blank));
        when(client.fetch(Provider.class, providerName)).thenReturn(Mono.empty());
        when(client.create(any(Provider.class))).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        when(client.update(any(Subscription.class))).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(migrationService.migrateLegacyProviders()).verifyComplete();
        StepVerifier.create(migrationService.migrateLegacyProviders()).verifyComplete();

        assertThat(first.getSpec().getProviderId()).isEqualTo(providerName);
        assertThat(second.getSpec().getProviderId()).isEqualTo(providerName);
        assertThat(first.getSpec().getProvider()).isEqualTo(" Netflix ");
        assertThat(blank.getSpec().getProviderId()).isNull();
        verify(client, times(1)).create(any(Provider.class));
        verify(client, times(2)).update(any(Subscription.class));
    }

    @Test
    void retriesAfterProviderCreationFailure() {
        var subscription = subscription("retry", "Netflix");
        var providerName = ProviderMigrationService.legacyProviderName("Netflix");
        var attempts = new AtomicInteger();

        when(client.listAll(eq(Subscription.class), any(ListOptions.class), any(Sort.class)))
                .thenAnswer(invocation -> Flux.just(subscription));
        when(client.fetch(Provider.class, providerName)).thenReturn(Mono.empty());
        when(client.create(any(Provider.class))).thenAnswer(invocation -> {
            if (attempts.getAndIncrement() == 0) {
                return Mono.error(new IllegalStateException("temporary failure"));
            }
            return Mono.just(invocation.getArgument(0));
        });
        when(client.update(any(Subscription.class))).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(migrationService.migrateLegacyProviders())
                .expectErrorMessage("temporary failure")
                .verify();
        StepVerifier.create(migrationService.migrateLegacyProviders()).verifyComplete();

        assertThat(subscription.getSpec().getProviderId()).isEqualTo(providerName);
        verify(client, times(2)).create(any(Provider.class));
        verify(client, times(1)).update(any(Subscription.class));
    }

    private static Subscription subscription(String name, String provider) {
        var metadata = new Metadata();
        metadata.setName(name);
        var spec = new SubscriptionSpec();
        spec.setProvider(provider);
        var subscription = new Subscription();
        subscription.setMetadata(metadata);
        subscription.setSpec(spec);
        return subscription;
    }
}
