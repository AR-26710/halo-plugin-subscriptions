package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import lombok.Data;

/**
 * 实际交易记录数据结构。
 *
 * <p>每次扣费的金额、货币、价格类型都可以不同。历史交易数据不可因套餐价格修改而自动改变。
 *
 * @author firefly
 */
@Data
@Schema(name = "TransactionSpec")
public class TransactionSpec {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 100, description = "交易名称或描述")
    private String name;

    @Schema(maxLength = 100, description = "订阅资源名称，对应 Subscription metadata.name")
    private String subscriptionId;

    @Schema(maxLength = 100, description = "账户资源名称，对应 Account metadata.name")
    private String accountId;

    @Schema(maxLength = 100, description = "供应商资源名称，对应 Provider metadata.name")
    private String providerId;

    @Schema(
            description = "交易类型",
            allowableValues = {
                "charge",
                "refund",
                "partial_refund",
                "gift",
                "manual_adjustment",
                "trial_conversion",
                "usage_credit"
            },
            defaultValue = "charge")
    private String transactionType = "charge";

    @Schema(
            description = "价格类型",
            allowableValues = {"standard", "promotional", "discounted", "trial", "free", "custom"},
            defaultValue = "standard")
    private String priceType = "standard";

    @Schema(description = "原价（优惠前）", minimum = "0")
    private Double originalAmount;

    @Schema(description = "实际支付金额（优惠后），退款时为负数，免费权益时为 0", minimum = "0")
    private Double actualAmount;

    @Schema(
            description = "本次交易的币种",
            allowableValues = {"CNY", "USD", "EUR", "GBP", "JPY", "HKD", "KRW", "SGD", "AUD", "CAD", "TWD"},
            defaultValue = "CNY",
            maxLength = 3)
    private String currency = "CNY";

    @Schema(description = "折扣金额（原价 - 实际支付金额）")
    private Double discountAmount;

    @Schema(maxLength = 500, description = "折扣/优惠说明，如 \"双十一5折\"、\"新用户首月\"")
    private String discountDescription;

    @Schema(description = "实际交易时间（UTC）")
    private OffsetDateTime transactionTime;

    @Schema(description = "对应权益开始时间（UTC）")
    private OffsetDateTime entitlementStart;

    @Schema(description = "对应权益结束时间（UTC）")
    private OffsetDateTime entitlementEnd;

    @Schema(
            description = "权益期限计算方式",
            allowableValues = {"billing_cycle", "fixed_days", "fixed_start_end", "custom", "unknown"})
    private String durationType;

    @Schema(description = "固定权益天数，durationType 为 fixed_days 时使用", minimum = "0")
    private Integer fixedDays;

    @Schema(maxLength = 64, description = "付款方式，对应 PaymentMethod spec.id")
    private String paymentMethod;

    @Schema(maxLength = 200, description = "付款账户备注")
    private String paymentAccount;

    @Schema(maxLength = 200, description = "交易参考编号，如支付单号、订单号")
    private String transactionReference;

    @Schema(maxLength = 200, description = "外部交易 ID，如 PayPal 交易号、Stripe PaymentIntent ID")
    private String externalTransactionId;

    @Schema(
            description = "交易状态",
            allowableValues = {
                "pending",
                "completed",
                "failed",
                "cancelled",
                "refunded",
                "partially_refunded",
                "processing"
            },
            defaultValue = "completed")
    private String status = "completed";

    @Schema(maxLength = 1000, description = "交易描述或备注")
    private String description;

    @Schema(description = "关联的权益周期，对应 EntitlementPeriod metadata.name")
    private String entitlementPeriodId;
}
