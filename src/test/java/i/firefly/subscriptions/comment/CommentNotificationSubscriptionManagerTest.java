package i.firefly.subscriptions.comment;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import i.firefly.subscriptions.comment.CommentNotificationSubscriptionManager.CommentNotificationSetting;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import run.halo.app.core.extension.User;
import run.halo.app.core.extension.notification.Subscription;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.notification.NotificationCenter;
import run.halo.app.plugin.ReactiveSettingFetcher;

@ExtendWith(MockitoExtension.class)
class CommentNotificationSubscriptionManagerTest {

    @Mock
    ReactiveExtensionClient client;

    @Mock
    NotificationCenter notificationCenter;

    @Mock
    ReactiveSettingFetcher settingFetcher;

    CommentNotificationSubscriptionManager manager;

    @BeforeEach
    void setUp() {
        manager = new CommentNotificationSubscriptionManager(client, notificationCenter, settingFetcher);
    }

    @Test
    void subscribesConfiguredRecipients() {
        stubSetting(new CommentNotificationSetting(true, List.of("alice", "bob")));
        when(client.listAll(eq(Subscription.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
        when(client.fetch(User.class, "alice")).thenReturn(Mono.just(user("alice")));
        when(client.fetch(User.class, "bob")).thenReturn(Mono.just(user("bob")));
        when(notificationCenter.subscribe(any(), any())).thenReturn(Mono.just(new Subscription()));

        StepVerifier.create(manager.reconcile()).expectNext(true).verifyComplete();

        verify(notificationCenter, times(2)).subscribe(any(), any());
        verify(notificationCenter, never()).unsubscribe(any(), any());
    }

    @Test
    void unsubscribesWhenDisabled() {
        stubSetting(new CommentNotificationSetting(false, List.of("alice")));
        when(client.listAll(eq(Subscription.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.just(managedSubscription("alice")));
        when(notificationCenter.unsubscribe(any(), any())).thenReturn(Mono.empty());

        StepVerifier.create(manager.reconcile()).expectNext(false).verifyComplete();

        verify(notificationCenter).unsubscribe(any(), any());
        verify(notificationCenter, never()).subscribe(any(), any());
    }

    @Test
    void skipsMissingRecipientAndReturnsFalseWhenNoneValid() {
        stubSetting(new CommentNotificationSetting(true, List.of("missing")));
        when(client.listAll(eq(Subscription.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
        when(client.fetch(User.class, "missing")).thenReturn(Mono.empty());

        StepVerifier.create(manager.reconcile()).expectNext(false).verifyComplete();

        verify(notificationCenter, never()).subscribe(any(), any());
    }

    private void stubSetting(CommentNotificationSetting setting) {
        when(settingFetcher.fetch(
                        eq(CommentNotificationSubscriptionManager.SETTING_GROUP), eq(CommentNotificationSetting.class)))
                .thenReturn(Mono.just(setting));
    }

    private static User user(String name) {
        var user = new User();
        user.setMetadata(new Metadata());
        user.getMetadata().setName(name);
        return user;
    }

    private static Subscription managedSubscription(String username) {
        var subscription = new Subscription();
        subscription.setMetadata(new Metadata());
        subscription.getMetadata().setName("notification-subscription-" + username);
        var spec = new Subscription.Spec();
        var subscriber = new Subscription.Subscriber();
        subscriber.setName(username);
        spec.setSubscriber(subscriber);
        spec.setUnsubscribeToken("token-" + username);
        spec.setReason(CommentNotificationSubscriptionManager.interestReason());
        subscription.setSpec(spec);
        return subscription;
    }
}
