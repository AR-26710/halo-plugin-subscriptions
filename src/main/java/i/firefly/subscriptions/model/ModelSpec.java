package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 订阅商业模式数据。
 *
 * @author firefly
 */
@Data
@Schema(name = "ModelSpec")
public class ModelSpec {

    @Schema(
            requiredMode = Schema.RequiredMode.REQUIRED,
            minLength = 1,
            maxLength = 64,
            pattern = "^(?:(?!model_)[a-z][a-z0-9_]*|model_[0-9a-f]{8})$",
            description = "稳定业务标识；系统生成的值为固定前缀加 8 位小写十六进制，创建后不应修改")
    private String id;

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 100, description = "显示名称")
    private String displayName;

    @Schema(maxLength = 500)
    private String description;

    @Schema(maxLength = 500, description = "模式图标图片地址")
    private String iconImage;

    @Schema(defaultValue = "false", description = "是否在选择列表中隐藏")
    private Boolean hidden;
}
