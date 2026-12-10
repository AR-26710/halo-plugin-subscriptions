package i.firefly.subscriptions.comment;

import i.firefly.subscriptions.event.SubscriptionCommentedEvent;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import run.halo.app.core.extension.content.Comment;
import run.halo.app.extension.ExtensionClient;
import run.halo.app.extension.ExtensionUtil;
import run.halo.app.extension.GroupVersionKind;
import run.halo.app.extension.Ref;
import run.halo.app.extension.controller.Controller;
import run.halo.app.extension.controller.ControllerBuilder;
import run.halo.app.extension.controller.Reconciler;

/**
 * 监听评论创建，为订阅记录的新评论发出插件事件。
 *
 * <p>Halo 核心只为文章与自定义页面发布评论事件，插件自定义模型需要自行监听 {@link Comment}。
 *
 * @author firefly
 */
@Component
@RequiredArgsConstructor
public class SubscriptionCommentReconciler implements Reconciler<Reconciler.Request> {

    static final String FINALIZER = "subscriptions.plugin.firefly.i/comment-notified";

    private static final GroupVersionKind SUBSCRIPTION_GVK =
            GroupVersionKind.fromExtension(i.firefly.subscriptions.model.Subscription.class);

    private final ExtensionClient client;

    private final ApplicationEventPublisher eventPublisher;

    @Override
    public Result reconcile(Request request) {
        client.fetch(Comment.class, request.name()).ifPresent(comment -> {
            if (ExtensionUtil.isDeleted(comment)) {
                if (ExtensionUtil.removeFinalizers(comment.getMetadata(), Set.of(FINALIZER))) {
                    client.update(comment);
                }
                return;
            }
            if (!Ref.groupKindEquals(comment.getSpec().getSubjectRef(), SUBSCRIPTION_GVK)) {
                return;
            }
            if (ExtensionUtil.addFinalizers(comment.getMetadata(), Set.of(FINALIZER))) {
                client.update(comment);
                eventPublisher.publishEvent(new SubscriptionCommentedEvent(this, comment));
            }
        });
        return Result.doNotRetry();
    }

    @Override
    public Controller setupWith(ControllerBuilder builder) {
        return builder.extension(new Comment())
                // 避免插件启动时对历史评论重复发送通知
                .syncAllOnStart(false)
                .build();
    }
}
