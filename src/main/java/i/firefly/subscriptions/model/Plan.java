package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;

/**
 * 订阅套餐或会员等级。
 *
 * <p>Plan 定义了订阅的价格、周期和权益配置。Subscription 可以引用 Plan， 但每次 Subscription 的价格和权益应以 Transaction 和 EntitlementPeriod 的实际记录为准。
 *
 * @author firefly
 */
@Data
@EqualsAndHashCode(callSuper = true)
@GVK(group = "subscription.plugin.firefly.i", version = "v1alpha1", kind = "Plan", plural = "plans", singular = "plan")
public class Plan extends AbstractExtension {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private PlanSpec spec;
}
