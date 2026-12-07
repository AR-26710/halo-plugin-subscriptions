package i.firefly.subscriptions.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import i.firefly.subscriptions.notification.SubscriptionReminderService.ReminderSetting;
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
class ReminderNotificationSubscriptionManagerTest {

    @Mock
    ReactiveExtensionClient client;

    @Mock
    NotificationCenter notificationCenter;

    @Mock
    ReactiveSettingFetcher settingFetcher;

    ReminderNotificationSubscriptionManager manager;

    @BeforeEach
    void setUp() {
        manager = new ReminderNotificationSubscriptionManager(client, notificationCenter, settingFetcher);
    }

    @Test
    void subscribesConfiguredRecipientsForBothReasonTypes() {
        stubSetting(new ReminderSetting(true, 7, 3, List.of("alice", "bob")));
        when(client.listAll(eq(Subscription.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
        when(client.fetch(User.class, "alice")).thenReturn(Mono.just(user("alice")));
        when(client.fetch(User.class, "bob")).thenReturn(Mono.just(user("bob")));
        when(notificationCenter.subscribe(any(), any())).thenReturn(Mono.just(new Subscription()));

        StepVerifier.create(manager.reconcile()).expectNext(true).verifyComplete();

        // 两个接收人 × 两个原因类型 = 4 次订阅
        verify(notificationCenter, times(4)).subscribe(any(), any());
        verify(notificationCenter, never()).unsubscribe(any(), any());
    }

    @Test
    void unsubscribesWhenDisabled() {
        stubSetting(new ReminderSetting(false, 7, 3, List.of("alice")));
        when(client.listAll(eq(Subscription.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.just(
                        managedSubscription("alice", SubscriptionReminderService.EXPIRY_REASON_TYPE),
                        managedSubscription("alice", SubscriptionReminderService.RENEWAL_REASON_TYPE)));
        when(notificationCenter.unsubscribe(any(), any())).thenReturn(Mono.empty());

        StepVerifier.create(manager.reconcile()).expectNext(false).verifyComplete();

        verify(notificationCenter, times(2)).unsubscribe(any(), any());
        verify(notificationCenter, never()).subscribe(any(), any());
    }

    @Test
    void skipsMissingRecipientAndReturnsFalseWhenNoneValid() {
        stubSetting(new ReminderSetting(true, 7, 3, List.of("missing")));
        when(client.listAll(eq(Subscription.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.empty());
        when(client.fetch(User.class, "missing")).thenReturn(Mono.empty());

        StepVerifier.create(manager.reconcile()).expectNext(false).verifyComplete();

        verify(notificationCenter, never()).subscribe(any(), any());
    }

    private void stubSetting(ReminderSetting setting) {
        when(settingFetcher.fetch(eq(ReminderNotificationSubscriptionManager.SETTING_GROUP), eq(ReminderSetting.class)))
                .thenReturn(Mono.just(setting));
    }

    private static User user(String name) {
        var user = new User();
        user.setMetadata(new Metadata());
        user.getMetadata().setName(name);
        return user;
    }

    private static Subscription managedSubscription(String username, String reasonType) {
        var subscription = new Subscription();
        subscription.setMetadata(new Metadata());
        subscription.getMetadata().setName("notification-subscription-" + username + "-" + reasonType);
        var spec = new Subscription.Spec();
        var subscriber = new Subscription.Subscriber();
        subscriber.setName(username);
        spec.setSubscriber(subscriber);
        spec.setUnsubscribeToken("token-" + username);
        spec.setReason(ReminderNotificationSubscriptionManager.interestReason(reasonType));
        subscription.setSpec(spec);
        return subscription;
    }
}
