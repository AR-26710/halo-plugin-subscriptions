package i.firefly.subscriptions.comment;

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
 * 按插件设置维护订阅评论通知的接收人订阅。
 *
 * <p>Halo 只向存在 {@code notification.halo.run/v1alpha1 Subscription} 记录的用户投递通知， 而订阅记录本身没有负责人字段，
 * 因此由插件在“评论通知”设置中选择接收用户，并在每次发送前同步订阅。
 *
 * @author firefly
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CommentNotificationSubscriptionManager {

    static final String SETTING_GROUP = "comment-notification";

    static final String REASON_TYPE = "plugin-subscriptions-new-comment";

    private static final GroupVersionKind SUBSCRIPTION_GVK =
            GroupVersionKind.fromExtension(i.firefly.subscriptions.model.Subscription.class);

    private final ReactiveExtensionClient client;

    private final NotificationCenter notificationCenter;

    private final ReactiveSettingFetcher settingFetcher;

    /**
     * 同步接收人订阅并返回是否应发送通知。
     *
     * @return 设置已启用且至少存在一个有效接收用户时为 {@code true}
     */
    public Mono<Boolean> reconcile() {
        return settingFetcher
                .fetch(SETTING_GROUP, CommentNotificationSetting.class)
                .defaultIfEmpty(CommentNotificationSetting.defaults())
                .flatMap(setting -> resolveExistingUsers(
                                setting.enabledOrDefault() ? setting.recipientsOrDefault() : List.of())
                        .flatMap(recipients -> reconcileRecipients(recipients)
                                .thenReturn(setting.enabledOrDefault() && !recipients.isEmpty())))
                .onErrorResume(error -> {
                    log.warn("[plugin-subscriptions] 同步评论通知接收人失败，跳过本次通知", error);
                    return Mono.just(false);
                });
    }

    private Mono<LinkedHashSet<String>> resolveExistingUsers(List<String> recipients) {
        return Flux.fromIterable(new LinkedHashSet<>(recipients))
                .concatMap(username -> client.fetch(User.class, username)
                        .filter(Predicate.not(ExtensionUtil::isDeleted))
                        .map(ignored -> username)
                        .switchIfEmpty(Mono.defer(() -> {
                            log.warn("[plugin-subscriptions] 评论通知接收用户 [{}] 不存在，已忽略", username);
                            return Mono.empty();
                        })))
                .collect(LinkedHashSet::new, LinkedHashSet::add);
    }

    private Mono<Void> reconcileRecipients(LinkedHashSet<String> desiredRecipients) {
        return listManagedSubscriptions().flatMap(existing -> applyDiff(existing, desiredRecipients));
    }

    private Mono<List<Subscription>> listManagedSubscriptions() {
        var options = ListOptions.builder()
                .andQuery(equal("spec.reason.reasonType", REASON_TYPE))
                .build();
        return client.listAll(Subscription.class, options, Sort.unsorted())
                .filter(Predicate.not(ExtensionUtil::isDeleted))
                .filter(CommentNotificationSubscriptionManager::isManaged)
                .collectList();
    }

    private Mono<Void> applyDiff(List<Subscription> existing, LinkedHashSet<String> desiredRecipients) {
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
                        Flux.fromIterable(removals).concatMap(this::unsubscribe),
                        Flux.fromIterable(additions).concatMap(this::subscribe))
                .then();
    }

    private Mono<Void> unsubscribe(String username) {
        return notificationCenter.unsubscribe(subscriber(username), interestReason());
    }

    private Mono<Void> subscribe(String username) {
        return notificationCenter
                .subscribe(subscriber(username), interestReason())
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
                || !Objects.equals(REASON_TYPE, reason.getReasonType())
                || StringUtils.isNotBlank(reason.getExpression())) {
            return false;
        }
        var subject = reason.getSubject();
        return subject != null
                && Objects.equals(SUBSCRIPTION_GVK.groupVersion().toString(), subject.getApiVersion())
                && Objects.equals(SUBSCRIPTION_GVK.kind(), subject.getKind())
                && StringUtils.isBlank(subject.getName());
    }

    static Subscription.InterestReason interestReason() {
        var reason = new Subscription.InterestReason();
        reason.setReasonType(REASON_TYPE);
        reason.setSubject(Subscription.ReasonSubject.builder()
                .apiVersion(SUBSCRIPTION_GVK.groupVersion().toString())
                .kind(SUBSCRIPTION_GVK.kind())
                .build());
        return reason;
    }

    private static Subscription.Subscriber subscriber(String username) {
        var subscriber = new Subscription.Subscriber();
        subscriber.setName(username);
        return subscriber;
    }

    /**
     * 评论通知设置。
     *
     * @param enabled 是否启用评论通知
     * @param recipients 接收通知的用户名列表
     */
    public record CommentNotificationSetting(Boolean enabled, List<String> recipients) {

        static CommentNotificationSetting defaults() {
            return new CommentNotificationSetting(false, List.of());
        }

        boolean enabledOrDefault() {
            return Boolean.TRUE.equals(enabled);
        }

        List<String> recipientsOrDefault() {
            return recipients == null ? List.of() : recipients;
        }
    }
}
