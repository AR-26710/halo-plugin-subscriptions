package i.firefly.subscriptions.comment;

import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.Subscription;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;
import run.halo.app.content.comment.CommentSubject;
import run.halo.app.extension.GroupVersionKind;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.extension.Ref;
import run.halo.app.infra.ExternalLinkProcessor;

/**
 * 订阅记录的评论主体扩展点。
 *
 * <p>详情页通过 {@code <halo:comment group="subscription.plugin.firefly.i" kind="Subscription" name="..."/>}
 * 渲染评论组件；该扩展点负责在管理端评论列表与评论永久链接中展示订阅标题和详情页地址。
 *
 * @author firefly
 */
@Component
@RequiredArgsConstructor
public class SubscriptionCommentSubject implements CommentSubject<Subscription> {

    private final ReactiveExtensionClient client;

    private final ExternalLinkProcessor externalLinkProcessor;

    private final GroupVersionKind gvk = GroupVersionKind.fromExtension(Subscription.class);

    @Override
    public Mono<Subscription> get(String name) {
        return client.fetch(Subscription.class, name);
    }

    @Override
    public Mono<SubjectDisplay> getSubjectDisplay(String name) {
        return get(name).flatMap(subscription -> {
            var subscriptionUrl = externalLinkProcessor.processLink("/subscriptions/" + name);
            var planId = subscription.getSpec() == null
                    ? null
                    : subscription.getSpec().getPlanId();
            if (!StringUtils.hasText(planId)) {
                return Mono.just(new SubjectDisplay(name, subscriptionUrl, "订阅"));
            }
            return client.fetch(Plan.class, planId)
                    .mapNotNull(plan ->
                            plan.getSpec() == null ? null : plan.getSpec().getName())
                    .filter(StringUtils::hasText)
                    .defaultIfEmpty(planId)
                    .map(displayName -> new SubjectDisplay(displayName, subscriptionUrl, "订阅"));
        });
    }

    @Override
    public boolean supports(Ref ref) {
        Assert.notNull(ref, "Subject ref must not be null.");
        return Objects.equals(gvk.group(), ref.getGroup()) && Objects.equals(gvk.kind(), ref.getKind());
    }
}
