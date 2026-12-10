package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;

/**
 * 实际交易及扣费记录。
 *
 * <p>Transaction 记录实际发生的财务事件。每次扣费的金额、货币、价格类型都可以不同， 不能假设每次价格相同。历史交易数据不可因套餐价格修改而自动改变。
 *
 * @author firefly
 */
@Data
@EqualsAndHashCode(callSuper = true)
@GVK(
        group = "subscription.plugin.firefly.i",
        version = "v1alpha1",
        kind = "Transaction",
        plural = "transactions",
        singular = "transaction")
public class Transaction extends AbstractExtension {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private TransactionSpec spec;
}
