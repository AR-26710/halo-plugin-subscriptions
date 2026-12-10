package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;

/**
 * 实际权益有效期。
 *
 * <p>EntitlementPeriod 记录订阅实际获得的服务权益时间范围。 与 Transaction 分离，不能假设一笔付款必然对应一个固定周期。 退款、赠送权益、人工调整可以没有对应的正常扣费记录。
 *
 * @author firefly
 */
@Data
@EqualsAndHashCode(callSuper = true)
@GVK(
        group = "subscription.plugin.firefly.i",
        version = "v1alpha1",
        kind = "EntitlementPeriod",
        plural = "entitlement_periods",
        singular = "entitlement_period")
public class EntitlementPeriod extends AbstractExtension {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private EntitlementPeriodSpec spec;
}
