package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 订阅权益类型数据。
 *
 * @author firefly
 */
@Data
@Schema(name = "BenefitTypeSpec")
public class BenefitTypeSpec {

    @Schema(
            requiredMode = Schema.RequiredMode.REQUIRED,
            minLength = 1,
            maxLength = 64,
            pattern = "^(?:(?!benefit_type_)[a-z][a-z0-9_]*|benefit_type_[0-9a-f]{8})$",
            description = "稳定业务标识；系统生成的值为固定前缀加 8 位小写十六进制，创建后不应修改")
    private String id;

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 100, description = "显示名称")
    private String displayName;

    @Schema(maxLength = 500)
    private String description;

    @Schema(defaultValue = "false", description = "是否在选择列表中隐藏")
    private Boolean hidden;
}
