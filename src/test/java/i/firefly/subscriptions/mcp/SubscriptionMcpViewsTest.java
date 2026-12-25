package i.firefly.subscriptions.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.EntitlementPeriodSpec;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.PlanSpec;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Map;
import org.junit.jupiter.api.Test;
import run.halo.app.extension.Metadata;

class SubscriptionMcpViewsTest {

    @Test
    void planViewExposesReadablePlanNameInsteadOfResourceName() {
        var plan = new Plan();
        plan.setMetadata(metadata("plan-p7dwpwa4"));
        var spec = new PlanSpec();
        spec.setName("视频会员");
        spec.setProviderId("provider-1");
        plan.setSpec(spec);

        var view = SubscriptionMcpViews.plan(plan);

        assertThat(view).containsEntry("planId", "plan-p7dwpwa4").containsEntry("planName", "视频会员");
        assertThat(view).doesNotContainKey("name");
    }

    @Test
    void periodViewResolvesPlanNameButKeepsPlanId() {
        var period = new EntitlementPeriod();
        period.setMetadata(metadata("entitlement-period-1"));
        var spec = new EntitlementPeriodSpec();
        spec.setName("视频会员 权益");
        spec.setPlanId("plan-p7dwpwa4");
        spec.setStartDate(OffsetDateTime.parse("2026-01-01T00:00:00+08:00"));
        spec.setEndDate(OffsetDateTime.parse("2026-02-01T00:00:00+08:00"));
        period.setSpec(spec);

        var view = SubscriptionMcpViews.period(
                period, OffsetDateTime.parse("2026-01-15T00:00:00+08:00"), Map.of("plan-p7dwpwa4", "视频会员"));

        assertThat(view)
                .containsEntry("planId", "plan-p7dwpwa4")
                .containsEntry("planName", "视频会员")
                .containsEntry("title", "视频会员 权益");
    }

    @Test
    void periodViewToleratesUnknownPlan() {
        var period = new EntitlementPeriod();
        period.setMetadata(metadata("entitlement-period-1"));
        var spec = new EntitlementPeriodSpec();
        spec.setPlanId("plan-unknown");
        period.setSpec(spec);

        var view = SubscriptionMcpViews.period(period, OffsetDateTime.parse("2026-01-15T00:00:00+08:00"), Map.of());

        assertThat(view).containsEntry("planId", "plan-unknown").containsEntry("planName", null);
    }

    @Test
    void periodViewRendersTimesInLocalTimeZone() {
        var period = new EntitlementPeriod();
        period.setMetadata(metadata("entitlement-period-1"));
        var spec = new EntitlementPeriodSpec();
        spec.setStartDate(OffsetDateTime.parse("2026-12-26T08:33:00Z"));
        period.setSpec(spec);

        var view = SubscriptionMcpViews.period(period, OffsetDateTime.parse("2026-12-26T12:00:00Z"), Map.of());

        var expected = OffsetDateTime.parse("2026-12-26T08:33:00Z")
                .atZoneSameInstant(ZoneId.systemDefault())
                .toOffsetDateTime()
                .toString();
        assertThat(view).containsEntry("startDate", expected);
    }

    private static Metadata metadata(String name) {
        var metadata = new Metadata();
        metadata.setName(name);
        return metadata;
    }
}
