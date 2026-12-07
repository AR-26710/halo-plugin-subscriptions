package i.firefly.subscriptions.event;

import org.springframework.context.ApplicationEvent;
import run.halo.app.core.extension.content.Comment;

/**
 * 订阅记录收到新评论事件。
 *
 * @author firefly
 */
public class SubscriptionCommentedEvent extends ApplicationEvent {

    private final transient Comment comment;

    public SubscriptionCommentedEvent(Object source, Comment comment) {
        super(source);
        this.comment = comment;
    }

    public Comment getComment() {
        return comment;
    }
}
