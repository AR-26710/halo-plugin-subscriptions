package i.firefly.subscriptions.vo;

import i.firefly.subscriptions.model.Transaction;
import i.firefly.subscriptions.common.Currencies;
import java.time.OffsetDateTime;
import lombok.Builder;
import lombok.Data;

/**
 * 供主题展示的实际支付交易只读视图对象。
 *
 * <p>只包含可公开显示的金额信息：原价、实付金额、优惠与交易时间。付款账户、交易编号、外部交易 ID 等内部字段不会出现在视图中。
 *
 * @author firefly
 */
@Data
@Builder
public class TransactionVo {

    private String id;

    private String name;

    private String transactionType;

    private String priceType;

    private Double originalAmount;

    private Double actualAmount;

    private Double paidAmount;

    private Double discountAmount;

    private String discountDescription;

    private String currency;

    private String currencyLabel;

    private String currencySymbol;

    private OffsetDateTime transactionTime;

    private String status;

    /**
     * 将交易记录转换为只读视图对象。
     *
     * @param transaction 交易记录
     * @return 交易记录视图对象，记录或 spec 为空时返回 {@code null}
     */
    public static TransactionVo from(Transaction transaction) {
        if (transaction == null || transaction.getSpec() == null) {
            return null;
        }
        var spec = transaction.getSpec();
        var metadata = transaction.getMetadata();
        var currency = Currencies.normalize(spec.getCurrency());
        var paidAmount = spec.getActualAmount() != null ? spec.getActualAmount() : spec.getOriginalAmount();
        return TransactionVo.builder()
                .id(metadata == null ? null : metadata.getName())
                .name(spec.getName())
                .transactionType(spec.getTransactionType())
                .priceType(spec.getPriceType())
                .originalAmount(spec.getOriginalAmount())
                .actualAmount(spec.getActualAmount())
                .paidAmount(paidAmount)
                .discountAmount(spec.getDiscountAmount())
                .discountDescription(spec.getDiscountDescription())
                .currency(currency)
                .currencyLabel(Currencies.label(currency))
                .currencySymbol(Currencies.symbol(currency))
                .transactionTime(spec.getTransactionTime())
                .status(spec.getStatus())
                .build();
    }
}
