package i.firefly.subscriptions;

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
import i.firefly.subscriptions.notification.SubscriptionReminderService;
import i.firefly.subscriptions.service.EntitlementPeriodStatusService;
import i.firefly.subscriptions.service.ProviderMigrationService;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.Scheme;
import run.halo.app.extension.SchemeManager;
import run.halo.app.extension.index.IndexSpecs;
import run.halo.app.plugin.BasePlugin;
import run.halo.app.plugin.PluginContext;

/**
 * Plugin main class to manage the lifecycle of the plugin.
 *
 * <p>This class must be public and have a public constructor.
 *
 * <p>Only one main class extending {@link BasePlugin} is allowed per plugin.
 *
 * @author firefly
 * @since 1.0.0
 */
@Component
@Slf4j
public class SubscriptionsPlugin extends BasePlugin {

    /** 自动过期巡检间隔。前端展示会实时按有效期推导状态，该间隔只影响资源中 status 字段的落库时机。 */
    private static final Duration EXPIRATION_CHECK_INTERVAL = Duration.ofMinutes(30);

    /** 到期与续费提醒巡检间隔，提醒标记保证同一周期不会重复发送。 */
    private static final Duration REMINDER_CHECK_INTERVAL = Duration.ofHours(1);

    private final SchemeManager schemeManager;
    private final ProviderMigrationService providerMigrationService;
    private final EntitlementPeriodStatusService entitlementPeriodStatusService;
    private final SubscriptionReminderService subscriptionReminderService;
    private Disposable migrationTask;
    private Disposable expirationTask;
    private Disposable reminderTask;

    public SubscriptionsPlugin(
            PluginContext pluginContext,
            SchemeManager schemeManager,
            ProviderMigrationService providerMigrationService,
            EntitlementPeriodStatusService entitlementPeriodStatusService,
            SubscriptionReminderService subscriptionReminderService) {
        super(pluginContext);
        this.schemeManager = schemeManager;
        this.providerMigrationService = providerMigrationService;
        this.entitlementPeriodStatusService = entitlementPeriodStatusService;
        this.subscriptionReminderService = subscriptionReminderService;
    }

    @Override
    public void start() {
        // 分类扩展
        schemeManager.register(Category.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<Category, String>single("spec.id", String.class)
                    .indexFunc(category -> category.getSpec().getId()));
            indexSpecs.add(IndexSpecs.<Category, String>single("spec.displayName", String.class)
                    .indexFunc(category -> category.getSpec().getDisplayName()));
            indexSpecs.add(IndexSpecs.<Category, String>single("spec.description", String.class)
                    .indexFunc(category -> category.getSpec().getDescription()));
        });
        schemeManager.register(Model.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<Model, String>single("spec.id", String.class)
                    .indexFunc(model -> model.getSpec().getId()));
            indexSpecs.add(IndexSpecs.<Model, String>single("spec.displayName", String.class)
                    .indexFunc(model -> model.getSpec().getDisplayName()));
            indexSpecs.add(IndexSpecs.<Model, String>single("spec.description", String.class)
                    .indexFunc(model -> model.getSpec().getDescription()));
        });
        schemeManager.register(BenefitType.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<BenefitType, String>single("spec.id", String.class)
                    .indexFunc(benefitType -> benefitType.getSpec().getId()));
            indexSpecs.add(IndexSpecs.<BenefitType, String>single("spec.displayName", String.class)
                    .indexFunc(benefitType -> benefitType.getSpec().getDisplayName()));
            indexSpecs.add(IndexSpecs.<BenefitType, String>single("spec.description", String.class)
                    .indexFunc(benefitType -> benefitType.getSpec().getDescription()));
        });
        schemeManager.register(PaymentMethod.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<PaymentMethod, String>single("spec.id", String.class)
                    .indexFunc(paymentMethod -> paymentMethod.getSpec().getId()));
            indexSpecs.add(IndexSpecs.<PaymentMethod, String>single("spec.name", String.class)
                    .indexFunc(paymentMethod -> paymentMethod.getSpec().getName()));
            indexSpecs.add(IndexSpecs.<PaymentMethod, String>single("spec.description", String.class)
                    .indexFunc(paymentMethod -> paymentMethod.getSpec().getDescription()));
        });
        schemeManager.register(Tag.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<Tag, String>single("spec.id", String.class)
                    .indexFunc(tag -> tag.getSpec().getId()));
            indexSpecs.add(IndexSpecs.<Tag, String>single("spec.name", String.class)
                    .indexFunc(tag -> tag.getSpec().getName()));
        });

        // 核心实体
        schemeManager.register(Provider.class);

        schemeManager.register(Account.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<Account, String>single("spec.providerId", String.class)
                    .indexFunc(account -> account.getSpec().getProviderId()));
        });

        schemeManager.register(Plan.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<Plan, String>single("spec.providerId", String.class)
                    .indexFunc(plan -> plan.getSpec().getProviderId()));
            indexSpecs.add(IndexSpecs.<Plan, String>single("spec.categoryId", String.class)
                    .indexFunc(plan -> plan.getSpec().getCategoryId()));
            indexSpecs.add(IndexSpecs.<Plan, String>single("spec.modelId", String.class)
                    .indexFunc(plan -> plan.getSpec().getModelId()));
            indexSpecs.add(IndexSpecs.<Plan, String>multi("spec.benefitTypes", String.class)
                    .indexFunc(plan -> plan.getSpec().getBenefitTypes() == null
                            ? Set.of()
                            : Set.copyOf(plan.getSpec().getBenefitTypes())));
            indexSpecs.add(IndexSpecs.<Plan, String>multi("spec.tags", String.class)
                    .indexFunc(plan -> plan.getSpec().getTags() == null
                            ? Set.of()
                            : Set.copyOf(plan.getSpec().getTags())));
            indexSpecs.add(IndexSpecs.<Plan, Boolean>single("spec.isActive", Boolean.class)
                    .indexFunc(plan -> plan.getSpec().getIsActive()));
            indexSpecs.add(IndexSpecs.<Plan, String>single("spec.name", String.class)
                    .indexFunc(plan -> plan.getSpec().getName()));
            indexSpecs.add(IndexSpecs.<Plan, String>single("spec.description", String.class)
                    .indexFunc(plan -> plan.getSpec().getDescription()));
        });

        schemeManager.register(Subscription.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<Subscription, String>single("spec.providerId", String.class)
                    .indexFunc(subscription -> subscription.getSpec().getProviderId()));
            indexSpecs.add(IndexSpecs.<Subscription, String>single("spec.accountId", String.class)
                    .indexFunc(subscription -> subscription.getSpec().getAccountId()));
            indexSpecs.add(IndexSpecs.<Subscription, String>single("spec.planId", String.class)
                    .indexFunc(subscription -> subscription.getSpec().getPlanId()));
            indexSpecs.add(IndexSpecs.<Subscription, String>single("spec.provider", String.class)
                    .indexFunc(subscription -> subscription.getSpec().getProvider()));
            // 未设置优先级的订阅按最大值索引，使升序排序时排在最后，兼容 displayOrder。
            indexSpecs.add(IndexSpecs.<Subscription, Integer>single("spec.priority", Integer.class)
                    .indexFunc(subscription -> subscription.getSpec().getPriority() == null
                            ? Integer.MAX_VALUE
                            : subscription.getSpec().getPriority()));
        });

        schemeManager.register(Transaction.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<Transaction, String>single("spec.subscriptionId", String.class)
                    .indexFunc(tx -> tx.getSpec().getSubscriptionId()));
            indexSpecs.add(IndexSpecs.<Transaction, String>single("spec.accountId", String.class)
                    .indexFunc(tx -> tx.getSpec().getAccountId()));
            indexSpecs.add(IndexSpecs.<Transaction, String>single("spec.providerId", String.class)
                    .indexFunc(tx -> tx.getSpec().getProviderId()));
            indexSpecs.add(IndexSpecs.<Transaction, String>single("spec.transactionType", String.class)
                    .indexFunc(tx -> tx.getSpec().getTransactionType()));
            indexSpecs.add(IndexSpecs.<Transaction, String>single("spec.status", String.class)
                    .indexFunc(tx -> tx.getSpec().getStatus()));
            indexSpecs.add(IndexSpecs.<Transaction, String>single("spec.currency", String.class)
                    .indexFunc(tx -> tx.getSpec().getCurrency()));
            indexSpecs.add(IndexSpecs.<Transaction, String>single("spec.priceType", String.class)
                    .indexFunc(tx -> tx.getSpec().getPriceType()));
            indexSpecs.add(IndexSpecs.<Transaction, Instant>single("spec.transactionTime", Instant.class)
                    .indexFunc(tx -> Optional.ofNullable(tx.getSpec().getTransactionTime())
                            .map(OffsetDateTime::toInstant)
                            .orElse(null)));
            indexSpecs.add(IndexSpecs.<Transaction, String>single("spec.entitlementPeriodId", String.class)
                    .indexFunc(tx -> tx.getSpec().getEntitlementPeriodId()));
        });

        schemeManager.register(EntitlementPeriod.class, indexSpecs -> {
            indexSpecs.add(IndexSpecs.<EntitlementPeriod, String>single("spec.subscriptionId", String.class)
                    .indexFunc(ep -> ep.getSpec().getSubscriptionId()));
            indexSpecs.add(IndexSpecs.<EntitlementPeriod, String>single("spec.parentPeriodId", String.class)
                    .indexFunc(ep -> ep.getSpec().getParentPeriodId()));
            indexSpecs.add(IndexSpecs.<EntitlementPeriod, String>single("spec.accountId", String.class)
                    .indexFunc(ep -> ep.getSpec().getAccountId()));
            indexSpecs.add(IndexSpecs.<EntitlementPeriod, String>single("spec.providerId", String.class)
                    .indexFunc(ep -> ep.getSpec().getProviderId()));
            indexSpecs.add(IndexSpecs.<EntitlementPeriod, String>single("spec.planId", String.class)
                    .indexFunc(ep -> ep.getSpec().getPlanId()));
            indexSpecs.add(IndexSpecs.<EntitlementPeriod, String>single("spec.periodType", String.class)
                    .indexFunc(ep -> ep.getSpec().getPeriodType()));
            indexSpecs.add(IndexSpecs.<EntitlementPeriod, String>single("spec.status", String.class)
                    .indexFunc(ep -> ep.getSpec().getStatus()));
            indexSpecs.add(IndexSpecs.<EntitlementPeriod, Instant>single("spec.startDate", Instant.class)
                    .indexFunc(ep -> Optional.ofNullable(ep.getSpec().getStartDate())
                            .map(OffsetDateTime::toInstant)
                            .orElse(null)));
        });

        migrationTask = providerMigrationService
                .migrateLegacyProviders()
                .doOnError(error -> log.error("Failed to migrate legacy subscription providers", error))
                .onErrorResume(error -> Mono.empty())
                .subscribe();

        // 插件启动时立即巡检一次，之后按固定间隔刷新，避免权益过期后状态停留在 active
        expirationTask = Flux.concat(
                        refreshExpiredPeriods(),
                        Flux.interval(EXPIRATION_CHECK_INTERVAL)
                                .onBackpressureDrop()
                                .concatMap(tick -> refreshExpiredPeriods()))
                .subscribe();

        reminderTask = Flux.concat(
                        refreshReminders(),
                        Flux.interval(REMINDER_CHECK_INTERVAL)
                                .onBackpressureDrop()
                                .concatMap(tick -> refreshReminders()))
                .subscribe();
    }

    private Mono<Void> refreshExpiredPeriods() {
        return entitlementPeriodStatusService
                .expireOutdatedPeriods()
                .then()
                .doOnError(error -> log.error("Failed to refresh expired entitlement periods", error))
                .onErrorResume(error -> Mono.empty());
    }

    private Mono<Void> refreshReminders() {
        return subscriptionReminderService
                .remindUpcomingPeriods()
                .then()
                .doOnError(error -> log.error("Failed to send subscription reminders", error))
                .onErrorResume(error -> Mono.empty());
    }

    @Override
    public void stop() {
        if (migrationTask != null) {
            migrationTask.dispose();
        }
        if (expirationTask != null) {
            expirationTask.dispose();
        }
        if (reminderTask != null) {
            reminderTask.dispose();
        }
        schemeManager.unregister(Scheme.buildFromType(EntitlementPeriod.class));
        schemeManager.unregister(Scheme.buildFromType(Transaction.class));
        schemeManager.unregister(Scheme.buildFromType(Plan.class));
        schemeManager.unregister(Scheme.buildFromType(Account.class));
        schemeManager.unregister(Scheme.buildFromType(Subscription.class));
        schemeManager.unregister(Scheme.buildFromType(Provider.class));
        schemeManager.unregister(Scheme.buildFromType(Tag.class));
        schemeManager.unregister(Scheme.buildFromType(PaymentMethod.class));
        schemeManager.unregister(Scheme.buildFromType(BenefitType.class));
        schemeManager.unregister(Scheme.buildFromType(Model.class));
        schemeManager.unregister(Scheme.buildFromType(Category.class));
    }
}
