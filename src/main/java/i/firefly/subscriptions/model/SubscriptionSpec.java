package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 订阅记录的数据结构。
 *
 * <p>Subscription 表示一个具体的订阅项目，引用 Account（平台账户）和可选的 Plan（套餐模板）。
 *
 * <p>价格、周期、状态与权益信息由 Plan 与 EntitlementPeriod 承载，Subscription 仅保存关联关系。
 *
 * @author firefly
 */
@Data
@Schema(name = "SubscriptionSpec")
public class SubscriptionSpec {

    @Schema(maxLength = 100, description = "平台或服务提供商旧文本，用于兼容历史数据")
    private String provider;

    @Schema(maxLength = 100, description = "供应商资源名称，对应 Provider metadata.name")
    private String providerId;

    @Schema(maxLength = 100, description = "账户资源名称，对应 Account metadata.name")
    private String accountId;

    @Schema(maxLength = 100, description = "套餐资源名称，对应 Plan metadata.name（可选）")
    private String planId;

    @Schema(maxLength = 500, description = "订阅图标图片地址")
    private String iconImage;

    @Schema(description = "是否为随附会员自动创建的订阅")
    private Boolean autoCreated;

    @Schema(description = "排序优先级，值越小越靠前；未设置时排在有优先级的订阅之后")
    private Integer priority;
}
