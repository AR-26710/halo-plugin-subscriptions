package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;

/**
 * 订阅业务分类。
 *
 * @author firefly
 */
@Data
@EqualsAndHashCode(callSuper = true)
@GVK(
        group = "subscription.plugin.firefly.i",
        version = "v1alpha1",
        kind = "Category",
        plural = "categories",
        singular = "category")
public class Category extends AbstractExtension {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private CategorySpec spec;
}
