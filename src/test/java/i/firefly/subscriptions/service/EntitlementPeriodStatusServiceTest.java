package i.firefly.subscriptions.service;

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

@ExtendWith(MockitoExtension.class)
class EntitlementPeriodStatusServiceTest {

    /** 判定逻辑用例的固定时间点，仅用于 {@link EntitlementPeriodStatusService#shouldExpire} 这类纯函数断言。 */
    private static final OffsetDateTime FIXED_NOW = OffsetDateTime.of(2026, 11, 24, 12, 0, 0, 0, ZoneOffset.UTC);

    @Mock
    ReactiveExtensionClient client;

    EntitlementPeriodStatusService service;

    @BeforeEach
    void setUp() {
        service = new EntitlementPeriodStatusService(client);
    }

    @Test
    void expiresEndedPeriodsOnlyAndKeepsManualStatuses() {
        var now = OffsetDateTime.now();
        var ended = period("ended", "active", now.minusDays(10), now.minusDays(1));
        var notStarted = period("not-started", "pending", now.plusDays(1), now.plusDays(10));
        var running = period("running", "active", now.minusDays(1), now.plusDays(1));
        var paused = period("paused", "paused", now.minusDays(10), now.minusDays(1));
        var revoked = period("revoked", "revoked", now.minusDays(10), now.minusDays(1));
        var alreadyExpired = period("already-expired", "expired", now.minusDays(10), now.minusDays(1));
        var withoutDates = period("without-dates", "active", null, null);
        var openEnded = period("open-ended", "active", now.minusDays(1), null);

        when(client.listAll(eq(EntitlementPeriod.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.just(
                        ended, notStarted, running, paused, revoked, alreadyExpired, withoutDates, openEnded));
        when(client.update(any(EntitlementPeriod.class)))
                .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(service.expireOutdatedPeriods())
                .assertNext(
                        updated -> assertThat(updated.getMetadata().getName()).isEqualTo("ended"))
                .assertNext(
                        updated -> assertThat(updated.getMetadata().getName()).isEqualTo("paused"))
                .verifyComplete();

        assertThat(ended.getSpec().getStatus()).isEqualTo("expired");
        assertThat(notStarted.getSpec().getStatus()).isEqualTo("pending");
        assertThat(paused.getSpec().getStatus()).isEqualTo("expired");
        assertThat(running.getSpec().getStatus()).isEqualTo("active");
        assertThat(revoked.getSpec().getStatus()).isEqualTo("revoked");
        assertThat(alreadyExpired.getSpec().getStatus()).isEqualTo("expired");
        assertThat(withoutDates.getSpec().getStatus()).isEqualTo("active");
        assertThat(openEnded.getSpec().getStatus()).isEqualTo("active");
    }

    @Test
    void skipsPeriodsWithoutStatusAndDoesNotFailOnEmptyList() {
        var now = OffsetDateTime.now();
        var missingStatus = period("missing-status", null, now.minusDays(10), now.minusDays(1));
        when(client.listAll(eq(EntitlementPeriod.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.just(missingStatus));

        StepVerifier.create(service.expireOutdatedPeriods()).verifyComplete();

        verify(client, never()).update(any(EntitlementPeriod.class));
    }

    @Test
    void treatsStartAndEndAsInclusive() {
        var atStart = period("at-start", "active", FIXED_NOW, FIXED_NOW.plusDays(1));
        var atEnd = period("at-end", "active", FIXED_NOW.minusDays(1), FIXED_NOW);

        assertThat(EntitlementPeriodStatusService.shouldExpire(atStart, FIXED_NOW))
                .isFalse();
        assertThat(EntitlementPeriodStatusService.shouldExpire(atEnd, FIXED_NOW))
                .isFalse();
    }

    @Test
    void keepsSweepingWhenOneUpdateFails() {
        var now = OffsetDateTime.now();
        var conflict = period("conflict", "active", now.minusDays(10), now.minusDays(1));
        var expired = period("expired-after-conflict", "active", now.minusDays(10), now.minusDays(1));

        when(client.listAll(eq(EntitlementPeriod.class), any(ListOptions.class), any(Sort.class)))
                .thenReturn(Flux.just(conflict, expired));
        when(client.update(any(EntitlementPeriod.class)))
                .thenReturn(Mono.error(new IllegalStateException("conflict")), Mono.just(expired));

        StepVerifier.create(service.expireOutdatedPeriods())
                .assertNext(
                        updated -> assertThat(updated.getMetadata().getName()).isEqualTo("expired-after-conflict"))
                .verifyComplete();
    }

    private static EntitlementPeriod period(String name, String status, OffsetDateTime start, OffsetDateTime end) {
        var spec = new EntitlementPeriodSpec();
        spec.setName(name);
        spec.setStatus(status);
        spec.setStartDate(start);
        spec.setEndDate(end);
        var metadata = new Metadata();
        metadata.setName(name);
        var period = new EntitlementPeriod();
        period.setMetadata(metadata);
        period.setSpec(spec);
        return period;
    }
}
