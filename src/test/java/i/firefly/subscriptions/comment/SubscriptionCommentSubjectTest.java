package i.firefly.subscriptions.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.PlanSpec;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.SubscriptionSpec;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import run.halo.app.content.comment.CommentSubject;
import run.halo.app.extension.GroupVersionKind;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.extension.Ref;
import run.halo.app.infra.ExternalLinkProcessor;

class SubscriptionCommentSubjectTest {

    private final ReactiveExtensionClient client = mock(ReactiveExtensionClient.class);

    private final ExternalLinkProcessor externalLinkProcessor = mock(ExternalLinkProcessor.class);

    private final SubscriptionCommentSubject subject = new SubscriptionCommentSubject(client, externalLinkProcessor);

    @Test
    void supportsOnlySubscriptionSubjectRef() {
        var gvk = GroupVersionKind.fromExtension(Subscription.class);

        assertThat(subject.supports(Ref.of("sub-1", gvk))).isTrue();
        assertThat(subject.supports(
                        Ref.of("sub-1", new GroupVersionKind("other.plugin.firefly.i", "v1alpha1", "Subscription"))))
                .isFalse();
        assertThat(subject.supports(Ref.of("sub-1", new GroupVersionKind(gvk.group(), gvk.version(), "Post"))))
                .isFalse();
    }

    @Test
    void buildsSubjectDisplayWithDetailLink() {
        var spec = new SubscriptionSpec();
        spec.setPlanId("plan-netflix");
        var subscription = new Subscription();
        subscription.setSpec(spec);
        var plan = new Plan();
        var planSpec = new PlanSpec();
        planSpec.setName("Netflix");
        plan.setSpec(planSpec);
        when(client.fetch(Subscription.class, "sub-1")).thenReturn(Mono.just(subscription));
        when(client.fetch(Plan.class, "plan-netflix")).thenReturn(Mono.just(plan));
        when(externalLinkProcessor.processLink("/subscriptions/sub-1"))
                .thenReturn("https://example.com/subscriptions/sub-1");

        var display = subject.getSubjectDisplay("sub-1").block();

        assertThat(display)
                .isEqualTo(
                        new CommentSubject.SubjectDisplay("Netflix", "https://example.com/subscriptions/sub-1", "订阅"));
    }

    @Test
    void fallsBackToNameWhenSpecMissing() {
        var subscription = new Subscription();
        when(client.fetch(Subscription.class, "sub-1")).thenReturn(Mono.just(subscription));
        when(externalLinkProcessor.processLink("/subscriptions/sub-1"))
                .thenReturn("https://example.com/subscriptions/sub-1");

        var display = subject.getSubjectDisplay("sub-1").block();

        assertThat(display).isNotNull();
        assertThat(display.title()).isEqualTo("sub-1");
    }
}
