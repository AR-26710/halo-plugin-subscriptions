package i.firefly.subscriptions.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.PlanSpec;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.SubscriptionSpec;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import run.halo.app.core.extension.content.Comment;
import run.halo.app.extension.ExtensionClient;
import run.halo.app.extension.GroupVersionKind;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.Ref;
import run.halo.app.infra.ExternalLinkProcessor;
import run.halo.app.notification.NotificationReasonEmitter;
import run.halo.app.notification.ReasonPayload;

@ExtendWith(MockitoExtension.class)
class SubscriptionCommentNotificationPublisherTest {

    @Mock
    ExtensionClient client;

    @Mock
    NotificationReasonEmitter notificationReasonEmitter;

    @Mock
    ExternalLinkProcessor externalLinkProcessor;

    @Mock
    CommentNotificationSubscriptionManager subscriptionManager;

    SubscriptionCommentNotificationPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new SubscriptionCommentNotificationPublisher(
                client, notificationReasonEmitter, externalLinkProcessor, subscriptionManager);
    }

    @Test
    void emitsReasonWithSubscriptionAndCommentAttributes() {
        var comment = comment("comment-1", "sub-1");
        when(client.fetch(Subscription.class, "sub-1")).thenReturn(Optional.of(subscription("sub-1", "plan-netflix")));
        var plan = new Plan();
        var planSpec = new PlanSpec();
        planSpec.setName("Netflix");
        plan.setSpec(planSpec);
        when(client.fetch(Plan.class, "plan-netflix")).thenReturn(Optional.of(plan));
        when(subscriptionManager.reconcile()).thenReturn(Mono.just(true));
        when(externalLinkProcessor.processLink("/subscriptions/sub-1"))
                .thenReturn("https://example.com/subscriptions/sub-1");
        when(notificationReasonEmitter.emit(eq(CommentNotificationSubscriptionManager.REASON_TYPE), any()))
                .thenReturn(Mono.empty());

        StepVerifier.create(publisher.publish(comment)).verifyComplete();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.function.Consumer<ReasonPayload.ReasonPayloadBuilder>> captor =
                ArgumentCaptor.forClass(java.util.function.Consumer.class);
        verify(notificationReasonEmitter)
                .emit(eq(CommentNotificationSubscriptionManager.REASON_TYPE), captor.capture());

        var payloadBuilder = ReasonPayload.builder();
        captor.getValue().accept(payloadBuilder);
        var payload = payloadBuilder.build();

        assertThat(payload.getSubject().getTitle()).isEqualTo("Netflix");
        assertThat(payload.getSubject().getUrl()).isEqualTo("https://example.com/subscriptions/sub-1");
        assertThat(payload.getAttributes())
                .containsEntry("subscriptionName", "sub-1")
                .containsEntry("subscriptionTitle", "Netflix")
                .containsEntry("commenter", "Alice")
                .containsEntry("content", "<p>nice</p>")
                .containsEntry("commentUrl", "https://example.com/subscriptions/sub-1#halo-comment=comment-1");
    }

    @Test
    void skipsWhenNotificationDisabled() {
        var comment = comment("comment-1", "sub-1");
        when(client.fetch(Subscription.class, "sub-1")).thenReturn(Optional.of(subscription("sub-1", "plan-netflix")));
        when(subscriptionManager.reconcile()).thenReturn(Mono.just(false));

        StepVerifier.create(publisher.publish(comment)).verifyComplete();

        verify(notificationReasonEmitter, never()).emit(any(), any());
    }

    @Test
    void buildsCommentPermalinkWithAnchor() {
        assertThat(SubscriptionCommentNotificationPublisher.commentPermalink(
                        "https://example.com/subscriptions/sub-1", "comment-1"))
                .isEqualTo("https://example.com/subscriptions/sub-1#halo-comment=comment-1");
    }

    private static Comment comment(String name, String subjectName) {
        var comment = new Comment();
        comment.setMetadata(new Metadata());
        comment.getMetadata().setName(name);
        var spec = new Comment.CommentSpec();
        spec.setSubjectRef(Ref.of(subjectName, GroupVersionKind.fromExtension(Subscription.class)));
        var owner = new Comment.CommentOwner();
        owner.setKind("User");
        owner.setName("alice");
        owner.setDisplayName("Alice");
        spec.setOwner(owner);
        spec.setContent("<p>nice</p>");
        comment.setSpec(spec);
        return comment;
    }

    private static Subscription subscription(String name, String planId) {
        var subscription = new Subscription();
        subscription.setMetadata(new Metadata());
        subscription.getMetadata().setName(name);
        subscription.setApiVersion("subscription.plugin.firefly.i/v1alpha1");
        subscription.setKind("Subscription");
        var spec = new SubscriptionSpec();
        spec.setPlanId(planId);
        subscription.setSpec(spec);
        return subscription;
    }
}
