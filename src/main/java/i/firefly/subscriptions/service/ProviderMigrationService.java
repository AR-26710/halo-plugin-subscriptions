package i.firefly.subscriptions.service;

import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.ProviderSpec;
import i.firefly.subscriptions.model.Subscription;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * 将旧订阅的供应商文本迁移为独立供应商资源。
 *
 * @author firefly
 */
@Component
public class ProviderMigrationService {

    private static final String LEGACY_PROVIDER_PREFIX = "legacy-provider-";

    private final ReactiveExtensionClient client;

    public ProviderMigrationService(ReactiveExtensionClient client) {
        this.client = client;
    }

    /**
     * 迁移所有尚未关联供应商的旧订阅。相同文本复用同一个确定命名的供应商，重复执行不会重复创建。
     *
     * @return 迁移完成信号
     */
    public Mono<Void> migrateLegacyProviders() {
        return client.listAll(Subscription.class, new ListOptions(), Sort.unsorted())
                .filter(ProviderMigrationService::requiresMigration)
                .groupBy(subscription -> subscription.getSpec().getProvider().trim())
                .flatMap(group -> group.collectList()
                        .flatMapMany(subscriptions -> ensureProvider(group.key())
                                .flatMapMany(provider -> Flux.fromIterable(subscriptions)
                                        .flatMap(subscription -> associate(subscription, provider)))))
                .then();
    }

    private Mono<Provider> ensureProvider(String displayName) {
        var name = legacyProviderName(displayName);
        return client.fetch(Provider.class, name).switchIfEmpty(Mono.defer(() -> {
            var spec = new ProviderSpec();
            spec.setDisplayName(displayName);
            var metadata = new Metadata();
            metadata.setName(name);
            var provider = new Provider();
            provider.setMetadata(metadata);
            provider.setSpec(spec);
            return client.create(provider);
        }));
    }

    private Mono<Subscription> associate(Subscription subscription, Provider provider) {
        subscription.getSpec().setProviderId(provider.getMetadata().getName());
        return client.update(subscription);
    }

    private static boolean requiresMigration(Subscription subscription) {
        if (subscription.getSpec() == null
                || StringUtils.hasText(subscription.getSpec().getProviderId())
                || !StringUtils.hasText(subscription.getSpec().getProvider())) {
            return false;
        }
        return subscription.getMetadata() == null || subscription.getMetadata().getDeletionTimestamp() == null;
    }

    static String legacyProviderName(String displayName) {
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(displayName.getBytes(StandardCharsets.UTF_8));
            return LEGACY_PROVIDER_PREFIX + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
