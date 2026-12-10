package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 套餐在某一计费周期下的参考价格。
 *
 * @author firefly
 */
@Data
@Schema(name = "PlanPrice")
public class PlanPrice {

    @Schema(
            description = "计费周期（参考值）",
            allowableValues = {
                "weekly",
                "monthly",
                "quarterly",
                "semi_annual",
                "yearly",
                "daily",
                "custom",
                "one_time",
                "usage_based",
                "irregular"
            },
            defaultValue = "monthly")
    private String billingCycle = "monthly";

    @Schema(description = "自定义周期数值，billingCycle 为 custom 时生效", minimum = "1")
    private Integer customInterval;

    @Schema(
            description = "自定义周期单位，billingCycle 为 custom 时生效",
            allowableValues = {"day", "week", "month", "year"})
    private String customIntervalUnit;

    @Schema(description = "该计费周期的标准价格（参考值），实际扣费以 Transaction 为准", minimum = "0")
    private Double standardPrice;
}
