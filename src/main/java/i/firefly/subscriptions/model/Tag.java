package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;

/**
 * 用户自定义订阅标签。
 *
 * @author firefly
 */
@Data
@EqualsAndHashCode(callSuper = true)
@GVK(group = "subscription.plugin.firefly.i", version = "v1alpha1", kind = "Tag", plural = "tags", singular = "tag")
public class Tag extends AbstractExtension {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private TagSpec spec;
}
