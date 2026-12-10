package i.firefly.subscriptions.notification;

import static run.halo.app.extension.index.query.Queries.equal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.User;
import run.halo.app.core.extension.notification.Subscription;
import run.halo.app.extension.ExtensionUtil;
import run.halo.app.extension.GroupVersionKind;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.notification.NotificationCenter;
import run.halo.app.plugin.ReactiveSettingFetcher;

/**
 * 按插件设置维护到期与续费提醒通知的接收人订阅。
 *
 * <p>Halo 只向存在 {@code notification.halo.run/v1alpha1 Subscription} 记录的用户投递通知， 而订阅记录本身没有负责人字段，
 * 因此由插件在“到期与续费提醒”设置中选择接收用户，并在每次发送前同步订阅。
 *
 * <p>到期提醒与续费提醒共用同一组接收人，因此会为每个接收人分别维护两个原因类型的订阅。
 *
 * @author firefly
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReminderNotificationSubscriptionManager {

    static final String SETTING_GROUP = "notification";

    private static final List<String> REASON_TYPES =
            List.of(SubscriptionReminderService.EXPIRY_REASON_TYPE, SubscriptionReminderService.RENEWAL_REASON_TYPE);

    private static final GroupVersionKind ENTITLEMENT_PERIOD_GVK =
            GroupVersionKind.fromExtension(i.firefly.subscriptions.model.EntitlementPeriod.class);

    private final ReactiveExtensionClient client;

    private final NotificationCenter notificationCenter;

    private final ReactiveSettingFetcher settingFetcher;

    /**
     * 同步接收人订阅并返回是否应发送提醒。
     *
     * @return 设置已启用且至少存在一个有效接收用户时为 {@code true}
     */
    public Mono<Boolean> reconcile() {
        return settingFetcher
                .fetch(SETTING_GROUP, SubscriptionReminderService.ReminderSetting.class)
                .defaultIfEmpty(SubscriptionReminderService.ReminderSetting.defaults())
                .flatMap(setting -> resolveExistingUsers(
                                setting.enabledOrDefault() ? setting.recipientsOrDefault() : List.of())
                        .flatMap(recipients -> reconcileRecipients(recipients)
                                .thenReturn(setting.enabledOrDefault() && !recipients.isEmpty())))
                .onErrorResume(error -> {
                    log.warn("[plugin-subscriptions] 同步到期续费提醒接收人失败，跳过本次提醒", error);
                    return Mono.just(false);
                });
    }

    private Mono<LinkedHashSet<String>> resolveExistingUsers(List<String> recipients) {
        return Flux.fromIterable(new LinkedHashSet<>(recipients))
                .concatMap(username -> client.fetch(User.class, username)
                        .filter(Predicate.not(ExtensionUtil::isDeleted))
                        .map(ignored -> username)
                        .switchIfEmpty(Mono.defer(() -> {
                            log.warn("[plugin-subscriptions] 到期续费提醒接收用户 [{}] 不存在，已忽略", username);
                            return Mono.empty();
                        })))
                .collect(LinkedHashSet::new, LinkedHashSet::add);
    }

    private Mono<Void> reconcileRecipients(LinkedHashSet<String> desiredRecipients) {
        return Flux.fromIterable(REASON_TYPES)
                .concatMap(reasonType -> listManagedSubscriptions(reasonType)
                        .flatMap(existing -> applyDiff(existing, desiredRecipients, reasonType)))
                .then();
    }

    private Mono<List<Subscription>> listManagedSubscriptions(String reasonType) {
        var options = ListOptions.builder()
                .andQuery(equal("spec.reason.reasonType", reasonType))
                .build();
        return client.listAll(Subscription.class, options, Sort.unsorted())
                .filter(Predicate.not(ExtensionUtil::isDeleted))
                .filter(ReminderNotificationSubscriptionManager::isManaged)
                .collectList();
    }

    private Mono<Void> applyDiff(
            List<Subscription> existing, LinkedHashSet<String> desiredRecipients, String reasonType) {
        var subscriptionsByUser = new LinkedHashMap<String, List<Subscription>>();
        for (var subscription : existing) {
            var username = subscription.getSpec().getSubscriber().getName();
            subscriptionsByUser
                    .computeIfAbsent(username, ignored -> new ArrayList<>())
                    .add(subscription);
        }

        var removals = subscriptionsByUser.keySet().stream()
                .filter(username -> !desiredRecipients.contains(username))
                .toList();
        var additions = desiredRecipients.stream()
                .filter(username -> !hasOneEnabledSubscription(subscriptionsByUser.get(username)))
                .toList();

        return Flux.concat(
                        Flux.fromIterable(removals).concatMap(username -> unsubscribe(username, reasonType)),
                        Flux.fromIterable(additions).concatMap(username -> subscribe(username, reasonType)))
                .then();
    }

    private Mono<Void> unsubscribe(String username, String reasonType) {
        return notificationCenter.unsubscribe(subscriber(username), interestReason(reasonType));
    }

    private Mono<Void> subscribe(String username, String reasonType) {
        return notificationCenter
                .subscribe(subscriber(username), interestReason(reasonType))
                .then();
    }

    private static boolean hasOneEnabledSubscription(List<Subscription> subscriptions) {
        return subscriptions != null
                && subscriptions.size() == 1
                && !subscriptions.getFirst().getSpec().isDisabled();
    }

    private static boolean isManaged(Subscription subscription) {
        if (subscription == null
                || subscription.getSpec() == null
                || subscription.getSpec().getSubscriber() == null
                || StringUtils.isBlank(subscription.getSpec().getSubscriber().getName())) {
            return false;
        }
        var reason = subscription.getSpec().getReason();
        if (reason == null
                || !REASON_TYPES.contains(reason.getReasonType())
                || StringUtils.isNotBlank(reason.getExpression())) {
            return false;
        }
        var subject = reason.getSubject();
        return subject != null
                && Objects.equals(ENTITLEMENT_PERIOD_GVK.groupVersion().toString(), subject.getApiVersion())
                && Objects.equals(ENTITLEMENT_PERIOD_GVK.kind(), subject.getKind())
                && StringUtils.isBlank(subject.getName());
    }

    static Subscription.InterestReason interestReason(String reasonType) {
        var reason = new Subscription.InterestReason();
        reason.setReasonType(reasonType);
        reason.setSubject(Subscription.ReasonSubject.builder()
                .apiVersion(ENTITLEMENT_PERIOD_GVK.groupVersion().toString())
                .kind(ENTITLEMENT_PERIOD_GVK.kind())
                .build());
        return reason;
    }

    private static Subscription.Subscriber subscriber(String username) {
        var subscriber = new Subscription.Subscriber();
        subscriber.setName(username);
        return subscriber;
    }
}
