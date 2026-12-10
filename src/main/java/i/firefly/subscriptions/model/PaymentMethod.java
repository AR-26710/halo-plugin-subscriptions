package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;

/**
 * 用户自定义付款方式。
 *
 * @author firefly
 */
@Data
@EqualsAndHashCode(callSuper = true)
@GVK(
        group = "subscription.plugin.firefly.i",
        version = "v1alpha1",
        kind = "PaymentMethod",
        plural = "paymentmethods",
        singular = "paymentmethod")
public class PaymentMethod extends AbstractExtension {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private PaymentMethodSpec spec;
}
