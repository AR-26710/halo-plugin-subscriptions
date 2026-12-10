package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Data;

/**
 * 订阅套餐数据结构。
 *
 * <p>Plan 表示一个订阅服务的标准套餐配置，包含价格、计费周期和权益信息。 Plan 的价格信息是参考值，实际价格以 Transaction 记录为准。
 *
 * @author firefly
 */
@Data
@Schema(name = "PlanSpec")
public class PlanSpec {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 100, description = "套餐名称")
    private String name;

    @Schema(maxLength = 100, description = "供应商资源名称，对应 Provider metadata.name")
    private String providerId;

    @Schema(maxLength = 64, description = "业务分类，对应 Category spec.id")
    private String categoryId;

    @Schema(maxLength = 64, description = "商业模式，对应 Model spec.id")
    private String modelId;

    @Schema(description = "权益类型列表，对应 BenefitType spec.id")
    private List<String> benefitTypes;

    @Schema(maxLength = 1000, description = "套餐描述")
    private String description;

    @Schema(
            description = "币种（参考值），实际币种以 Transaction 为准",
            allowableValues = {"CNY", "USD", "EUR", "GBP", "JPY", "HKD", "KRW", "SGD", "AUD", "CAD", "TWD"},
            defaultValue = "CNY",
            maxLength = 3)
    private String currency = "CNY";

    @Schema(description = "各计费周期的标准价格（参考值），同一套餐可配置多个计费周期；实际扣费以 Transaction 为准")
    private List<PlanPrice> prices;

    @Schema(
            description = "续费机制（参考值）",
            allowableValues = {"auto_renew", "manual_renew", "non_renewing", "usage_billed", "unknown"},
            defaultValue = "unknown")
    private String renewalType = "unknown";

    @Schema(maxLength = 64, description = "付款机制（参考值），对应 PaymentType")
    private String paymentType;

    @Schema(description = "是否为会员等级，true 表示 Plan 代表某个会员等级")
    private Boolean isMembershipTier;

    @Schema(description = "随附会员的套餐模板资源名称列表，对应 Plan metadata.name；开通该套餐时会自动生成对应权益周期")
    private List<String> includedPlanIds;

    @Schema(maxLength = 50, description = "会员等级顺序，用于排序显示")
    private String tierOrder;

    @Schema(description = "是否当前有效")
    private Boolean isActive = true;

    @Schema(maxLength = 10, description = "套餐生效开始日期，格式 yyyy-MM-dd")
    private String effectiveStartDate;

    @Schema(maxLength = 10, description = "套餐生效结束日期，格式 yyyy-MM-dd")
    private String effectiveEndDate;

    @Schema(description = "套餐标签列表")
    private List<String> tags;
}
