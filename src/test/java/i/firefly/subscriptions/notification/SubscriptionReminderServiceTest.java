package i.firefly.subscriptions.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.EntitlementPeriodSpec;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.notification.NotificationReasonEmitter;
import run.halo.app.plugin.ReactiveSettingFetcher;

@ExtendWith(MockitoExtension.class)
class SubscriptionReminderServiceTest {

    @Mock
    ReactiveExtensionClient client;

    @Mock
    NotificationReasonEmitter notificationReasonEmitter;

    @Mock
    ReactiveSettingFetcher settingFetcher;

    @Mock
    ReminderNotificationSubscriptionManager subscriptionManager;

    SubscriptionReminderService service;

    @BeforeEach
    void setUp() {
        service =
                new SubscriptionReminderService(client, notificationReasonEmitter, settingFetcher, subscriptionManager);
    }

    @Test
    void remindsExpiringPeriodWithinWindowAndRecordsMarker() {
        var period = period("netflix", "active", OffsetDateTime.now().plusDays(3));
        stubSetting(new SubscriptionReminderService.ReminderSetting(true, 7, 3, List.of("alice")));
        when(subscriptionManager.reconcile()).thenReturn(Mono.just(true));
        when(client.listAll(eq(EntitlementPeriod.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.just(period));
        when(notificationReasonEmitter.emit(eq(SubscriptionReminderService.EXPIRY_REASON_TYPE), any()))
                .thenReturn(Mono.empty());
        when(client.update(any(EntitlementPeriod.class)))
                .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(service.remindUpcomingPeriods()).verifyComplete();

        verify(notificationReasonEmitter).emit(eq(SubscriptionReminderService.EXPIRY_REASON_TYPE), any());
        assertThat(period.getMetadata().getAnnotations())
                .containsKey(SubscriptionReminderService.EXPIRY_REMINDER_ANNOTATION);
    }

    @Test
    void skipsPeriodOutsideReminderWindow() {
        var period = period("netflix", "active", OffsetDateTime.now().plusDays(30));
        stubSetting(new SubscriptionReminderService.ReminderSetting(true, 7, 3, List.of("alice")));
        when(subscriptionManager.reconcile()).thenReturn(Mono.just(true));
        when(client.listAll(eq(EntitlementPeriod.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.just(period));

        StepVerifier.create(service.remindUpcomingPeriods()).verifyComplete();

        verify(notificationReasonEmitter, never()).emit(any(), any());
        verify(client, never()).update(any(EntitlementPeriod.class));
    }

    @Test
    void skipsAlreadyRemindedPeriod() {
        var period = period("netflix", "active", OffsetDateTime.now().plusDays(3));
        period.getMetadata()
                .setAnnotations(new java.util.HashMap<>(java.util.Map.of(
                        SubscriptionReminderService.EXPIRY_REMINDER_ANNOTATION,
                        period.getSpec().getEndDate().toString())));
        stubSetting(new SubscriptionReminderService.ReminderSetting(true, 7, 3, List.of("alice")));
        when(subscriptionManager.reconcile()).thenReturn(Mono.just(true));
        when(client.listAll(eq(EntitlementPeriod.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.just(period));

        StepVerifier.create(service.remindUpcomingPeriods()).verifyComplete();

        verify(notificationReasonEmitter, never()).emit(any(), any());
    }

    @Test
    void skipsExpiredAndRevokedPeriods() {
        var expired = period("expired", "expired", OffsetDateTime.now().plusDays(3));
        var revoked = period("revoked", "revoked", OffsetDateTime.now().plusDays(3));
        stubSetting(new SubscriptionReminderService.ReminderSetting(true, 7, 3, List.of("alice")));
        when(subscriptionManager.reconcile()).thenReturn(Mono.just(true));
        when(client.listAll(eq(EntitlementPeriod.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.just(expired, revoked));

        StepVerifier.create(service.remindUpcomingPeriods()).verifyComplete();

        verify(notificationReasonEmitter, never()).emit(any(), any());
    }

    @Test
    void doesNothingWhenReconcileReturnsFalse() {
        when(subscriptionManager.reconcile()).thenReturn(Mono.just(false));

        StepVerifier.create(service.remindUpcomingPeriods()).verifyComplete();

        verify(client, never()).listAll(any(), any(ListOptions.class), any(Sort.class));
        verify(notificationReasonEmitter, never()).emit(any(), any());
    }

    @Test
    void calculatesReminderWindowByCalendarDay() {
        var now = OffsetDateTime.of(2026, 11, 24, 12, 0, 0, 0, ZoneOffset.UTC);

        assertThat(SubscriptionReminderService.shouldRemind(now, now.plusDays(7), 7))
                .isTrue();
        assertThat(SubscriptionReminderService.shouldRemind(now, now.plusDays(8), 7))
                .isFalse();
        assertThat(SubscriptionReminderService.shouldRemind(now, now.minusDays(1), 7))
                .isFalse();
        assertThat(SubscriptionReminderService.shouldRemind(now, null, 7)).isFalse();
    }

    private void stubSetting(SubscriptionReminderService.ReminderSetting setting) {
        when(settingFetcher.fetch(
                        SubscriptionReminderService.SETTING_GROUP, SubscriptionReminderService.ReminderSetting.class))
                .thenReturn(Mono.just(setting));
    }

    private static EntitlementPeriod period(String name, String status, OffsetDateTime endDate) {
        var spec = new EntitlementPeriodSpec();
        spec.setName(name);
        spec.setStatus(status);
        spec.setEndDate(endDate);
        var metadata = new Metadata();
        metadata.setName(name);
        var period = new EntitlementPeriod();
        period.setMetadata(metadata);
        period.setSpec(spec);
        return period;
    }
}
