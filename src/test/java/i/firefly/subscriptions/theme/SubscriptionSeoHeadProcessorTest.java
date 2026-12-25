package i.firefly.subscriptions.theme;

import static org.assertj.core.api.Assertions.assertThat;

import i.firefly.subscriptions.vo.SubscriptionVo;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class SubscriptionSeoHeadProcessorTest {

    private final SubscriptionSeoHeadProcessor processor = new SubscriptionSeoHeadProcessor(null, null);

    @Test
    void buildDescriptionUsesSourceLanguage() {
        var subscription = SubscriptionVo.builder()
                .provider("Netflix")
                .planName("标准套餐")
                .planDescription("支持两台设备")
                .build();

        assertThat(processor.buildDescription(subscription, null)).isEqualTo("订阅于 Netflix，套餐：标准套餐。支持两台设备");
    }

    @Test
    void buildDescriptionFollowsRequestedLocale() {
        var subscription = SubscriptionVo.builder()
                .provider("Netflix")
                .planName("Standard")
                .planDescription("Supports two devices")
                .build();

        assertThat(processor.buildDescription(subscription, Locale.ENGLISH))
                .isEqualTo("Subscription for Netflix, plan: Standard. Supports two devices");
    }

    @Test
    void buildDescriptionFallsBackWhenFieldsMissing() {
        var empty = SubscriptionVo.builder().build();
        assertThat(processor.buildDescription(empty, null)).isEqualTo("订阅记录详情");
        assertThat(processor.buildDescription(empty, Locale.ENGLISH)).isEqualTo("Subscription details");

        var planOnly = SubscriptionVo.builder().planName("Standard").build();
        assertThat(processor.buildDescription(planOnly, Locale.ENGLISH)).isEqualTo("Plan: Standard");
    }
}
