package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;

/**
 * 平台账户。
 *
 * <p>一个 Provider 可以拥有多个 Account。一个 Account 可以拥有多个 Subscription。
 *
 * @author firefly
 */
@Data
@EqualsAndHashCode(callSuper = true)
@GVK(
        group = "subscription.plugin.firefly.i",
        version = "v1alpha1",
        kind = "Account",
        plural = "accounts",
        singular = "account")
public class Account extends AbstractExtension {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private AccountSpec spec;
}
