package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import lombok.Data;

/**
 * 权益有效期数据结构。
 *
 * <p>记录订阅实际获得的服务权益时间范围。 实际权益期限以平台提供的信息或用户填写的信息为准，支持任意权益期限（1 小时、3 天、45 天等）。
 *
 * @author firefly
 */
@Data
@Schema(name = "EntitlementPeriodSpec")
public class EntitlementPeriodSpec {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 100, description = "权益周期名称")
    private String name;

    @Schema(maxLength = 100, description = "订阅资源名称，对应 Subscription metadata.name")
    private String subscriptionId;

    @Schema(maxLength = 100, description = "上级权益周期资源名称，对应 EntitlementPeriod metadata.name；随附会员自动生成时填写")
    private String parentPeriodId;

    @Schema(maxLength = 100, description = "关联交易资源名称，对应 Transaction metadata.name")
    private String transactionId;

    @Schema(maxLength = 100, description = "账户资源名称，对应 Account metadata.name")
    private String accountId;

    @Schema(maxLength = 100, description = "供应商资源名称，对应 Provider metadata.name")
    private String providerId;

    @Schema(maxLength = 100, description = "套餐模板资源名称，对应 Plan metadata.name（可选）")
    private String planId;

    @Schema(description = "权益实际开始时间（UTC）")
    private OffsetDateTime startDate;

    @Schema(description = "权益实际结束时间（UTC）")
    private OffsetDateTime endDate;

    @Schema(
            description = "权益期限类型",
            allowableValues = {
                "trial",
                "promotional",
                "regular",
                "extension",
                "manual_adjustment",
                "gift",
                "compensation"
            },
            defaultValue = "regular")
    private String periodType = "regular";

    @Schema(
            description = "权益状态",
            allowableValues = {"pending", "active", "expired", "revoked", "paused"},
            defaultValue = "active")
    private String status = "active";

    @Schema(
            description = "权益来源方式",
            allowableValues = {
                "purchase",
                "trial_signup",
                "auto_renewal",
                "manual_renewal",
                "gift",
                "promotion",
                "manual_adjustment",
                "compensation",
                "refund"
            },
            defaultValue = "purchase")
    private String source = "purchase";

    @Schema(description = "是否自动续费（权益到期后是否自动扣取下一期）")
    private Boolean autoRenew = false;

    @Schema(description = "预计下次扣费日期（仅为预测，实际以 Transaction 为准）")
    private OffsetDateTime nextBillingDate;

    @Schema(description = "预计下次扣费金额（仅为预测，实际以 Transaction 为准）")
    private Double estimatedNextBillingAmount;

    @Schema(
            description = "预计下次扣费币种",
            allowableValues = {"CNY", "USD", "EUR", "GBP", "JPY", "HKD", "KRW", "SGD", "AUD", "CAD", "TWD"},
            maxLength = 3)
    private String estimatedNextBillingCurrency;

    @Schema(maxLength = 64, description = "会员等级或套餐标识")
    private String membershipTier;

    @Schema(maxLength = 1000, description = "权益描述或备注")
    private String description;
}
