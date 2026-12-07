package i.firefly.subscriptions.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class BillingCyclesTest {

    @Test
    void labelsCoverDocumentedCyclesAndCustomIntervals() {
        assertThat(BillingCycles.label("monthly")).isEqualTo("每月");
        assertThat(BillingCycles.label("semi_annual")).isEqualTo("每半年");
        assertThat(BillingCycles.label("one_time")).isEqualTo("一次性付款");
        assertThat(BillingCycles.label("usage_based")).isEqualTo("按使用量计费");
        assertThat(BillingCycles.label("custom", 3, "week")).isEqualTo("每 3 周");
        assertThat(BillingCycles.label("custom", 45, "day")).isEqualTo("每 45 天");
        assertThat(BillingCycles.label("custom", 2, "month")).isEqualTo("每 2 个月");
        assertThat(BillingCycles.label("unknown")).isEqualTo("unknown");
        assertThat(BillingCycles.label(null)).isEmpty();
    }

    @Test
    void monthlyCostSupportsFixedAndCustomCycles() {
        assertThat(BillingCycles.monthlyCost(30.0, "monthly", null, null)).isEqualTo(30.0);
        assertThat(BillingCycles.monthlyCost(30.0, "yearly", null, null)).isEqualTo(2.5);
        assertThat(BillingCycles.monthlyCost(12.0, "weekly", null, null)).isCloseTo(52.0, within(0.0001));
        assertThat(BillingCycles.monthlyCost(120.0, "custom", 2, "month")).isEqualTo(60.0);
        assertThat(BillingCycles.monthlyCost(30.0, "custom", 3, "week")).isCloseTo(43.3333, within(0.001));
        assertThat(BillingCycles.monthlyCost(30.0, "one_time", null, null)).isZero();
        assertThat(BillingCycles.monthlyCost(30.0, "usage_based", null, null)).isZero();
        assertThat(BillingCycles.monthlyCost(30.0, "custom", null, "month")).isZero();
        assertThat(BillingCycles.monthlyCost(null, "monthly", null, null)).isZero();
    }

    @Test
    void labelsAreReadOnly() {
        assertThat(BillingCycles.labels()).containsEntry("monthly", "每月").containsEntry("yearly", "每年");
        assertThatThrownBy(() -> BillingCycles.labels().put("x", "y"))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
