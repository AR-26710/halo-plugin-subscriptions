package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 付款方式数据。
 *
 * @author firefly
 */
@Data
@Schema(name = "PaymentMethodSpec")
public class PaymentMethodSpec {

    @Schema(
            requiredMode = Schema.RequiredMode.REQUIRED,
            minLength = 1,
            maxLength = 64,
            pattern = "^(?:(?!payment_method_)[a-z][a-z0-9_]*|payment_method_[0-9a-f]{8})$",
            description = "稳定业务标识；系统生成的值为固定前缀加 8 位小写十六进制，创建后不应修改")
    private String id;

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 100, description = "付款方式名称")
    private String name;

    @Schema(maxLength = 500, description = "付款方式图标图片地址")
    private String iconImage;

    @Schema(maxLength = 500)
    private String description;
}
