package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;

/**
 * 订阅权益类型。
 *
 * @author firefly
 */
@Data
@EqualsAndHashCode(callSuper = true)
@GVK(
        group = "subscription.plugin.firefly.i",
        version = "v1alpha1",
        kind = "BenefitType",
        plural = "benefittypes",
        singular = "benefittype")
public class BenefitType extends AbstractExtension {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private BenefitTypeSpec spec;
}
