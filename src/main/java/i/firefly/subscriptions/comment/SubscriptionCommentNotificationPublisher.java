package i.firefly.subscriptions.comment;

import i.firefly.subscriptions.event.SubscriptionCommentedEvent;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.Subscription;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.content.Comment;
import run.halo.app.core.extension.notification.Reason;
import run.halo.app.extension.ExtensionClient;
import run.halo.app.infra.ExternalLinkProcessor;
import run.halo.app.notification.NotificationReasonEmitter;
import run.halo.app.notification.UserIdentity;

/**
 * 将订阅记录的新评论转换为 Halo 通知原因并发送。
 *
 * @author firefly
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SubscriptionCommentNotificationPublisher {

    private static final Duration EMIT_TIMEOUT = Duration.ofSeconds(30);

    private final ExtensionClient client;

    private final NotificationReasonEmitter notificationReasonEmitter;

    private final ExternalLinkProcessor externalLinkProcessor;

    private final CommentNotificationSubscriptionManager subscriptionManager;

    @Async
    @EventListener(SubscriptionCommentedEvent.class)
    public void onSubscriptionCommented(SubscriptionCommentedEvent event) {
        try {
            publish(event.getComment()).block(EMIT_TIMEOUT);
        } catch (Exception e) {
            log.warn("[plugin-subscriptions] 发送订阅评论通知失败", e);
        }
    }

    Mono<Void> publish(Comment comment) {
        var subjectRef = comment.getSpec().getSubjectRef();
        if (subjectRef == null) {
            return Mono.empty();
        }
        return Mono.justOrEmpty(client.fetch(Subscription.class, subjectRef.getName()))
                .flatMap(subscription -> subscriptionManager
                        .reconcile()
                        .filter(Boolean::booleanValue)
                        .flatMap(ignored -> emit(comment, subscription)))
                .onErrorResume(error -> {
                    log.warn("[plugin-subscriptions] 发送订阅评论通知失败", error);
                    return Mono.empty();
                });
    }

    private Mono<Void> emit(Comment comment, Subscription subscription) {
        var subscriptionName = subscription.getMetadata().getName();
        var subscriptionTitle = resolveSubscriptionTitle(subscription);
        var subscriptionUrl = externalLinkProcessor.processLink("/subscriptions/" + subscriptionName);
        var owner = comment.getSpec().getOwner();

        var attributes = new HashMap<String, Object>();
        attributes.put("subscriptionName", subscriptionName);
        attributes.put("subscriptionTitle", subscriptionTitle);
        attributes.put("subscriptionUrl", subscriptionUrl);
        attributes.put("commenter", owner == null ? "" : owner.getDisplayName());
        attributes.put("commentName", comment.getMetadata().getName());
        attributes.put(
                "commentUrl",
                commentPermalink(subscriptionUrl, comment.getMetadata().getName()));
        attributes.put("content", comment.getSpec().getContent());

        var reasonSubject = Reason.Subject.builder()
                .apiVersion(subscription.getApiVersion())
                .kind(subscription.getKind())
                .name(subscriptionName)
                .title(subscriptionTitle)
                .url(subscriptionUrl)
                .build();

        return notificationReasonEmitter.emit(
                CommentNotificationSubscriptionManager.REASON_TYPE,
                builder -> builder.attributes(attributes)
                        .author(identityFrom(owner))
                        .subject(reasonSubject));
    }

    private String resolveSubscriptionTitle(Subscription subscription) {
        var subscriptionName = subscription.getMetadata().getName();
        if (subscription.getSpec() == null
                || StringUtils.isBlank(subscription.getSpec().getPlanId())) {
            return subscriptionName;
        }
        var planId = subscription.getSpec().getPlanId();
        var plan = client.fetch(Plan.class, planId).orElse(null);
        if (plan != null
                && plan.getSpec() != null
                && StringUtils.isNotBlank(plan.getSpec().getName())) {
            return plan.getSpec().getName();
        }
        return planId;
    }

    static String commentPermalink(String subjectUrl, String commentName) {
        return subjectUrl + "#halo-comment=" + URLEncoder.encode(commentName, StandardCharsets.UTF_8);
    }

    static UserIdentity identityFrom(Comment.CommentOwner owner) {
        if (owner == null) {
            return UserIdentity.of("system");
        }
        if (Comment.CommentOwner.KIND_EMAIL.equals(owner.getKind())) {
            return UserIdentity.anonymousWithEmail(owner.getName());
        }
        return UserIdentity.of(owner.getName());
    }
}
