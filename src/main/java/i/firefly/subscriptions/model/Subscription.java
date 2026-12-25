package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Comparator;
import lombok.Data;
import lombok.EqualsAndHashCode;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;
import run.halo.app.extension.GroupVersionKind;

/**
 * 订阅记录。
 *
 * @author firefly
 */
@Data
@EqualsAndHashCode(callSuper = true)
@GVK(
        group = "subscription.plugin.firefly.i",
        version = "v1alpha1",
        kind = "Subscription",
        plural = "subscriptions",
        singular = "subscription")
public class Subscription extends AbstractExtension {

    public static final GroupVersionKind GVK =
            new GroupVersionKind("subscription.plugin.firefly.i", "v1alpha1", "Subscription");

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private SubscriptionSpec spec;

    /**
     * 控制台与主题端共用的展示顺序：优先级升序，未设置优先级的排最后； 优先级相同时按创建时间倒序，最后按名称升序。
     *
     * @return 订阅展示顺序比较器
     */
    public static Comparator<Subscription> displayOrder() {
        return Comparator.comparingInt((Subscription subscription) ->
                        subscription.getSpec() != null && subscription.getSpec().getPriority() != null
                                ? subscription.getSpec().getPriority()
                                : Integer.MAX_VALUE)
                .thenComparing(
                        subscription -> subscription.getMetadata() == null
                                ? null
                                : subscription.getMetadata().getCreationTimestamp(),
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(
                        subscription -> subscription.getMetadata() == null
                                ? null
                                : subscription.getMetadata().getName(),
                        Comparator.nullsLast(Comparator.naturalOrder()));
    }
}
