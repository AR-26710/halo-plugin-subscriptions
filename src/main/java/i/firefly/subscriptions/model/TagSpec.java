package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 订阅标签数据。
 *
 * @author firefly
 */
@Data
@Schema(name = "TagSpec")
public class TagSpec {

    @Schema(
            requiredMode = Schema.RequiredMode.REQUIRED,
            minLength = 1,
            maxLength = 64,
            pattern = "^(?:(?!tag_)[a-z][a-z0-9_]*|tag_[0-9a-f]{8})$",
            description = "稳定业务标识；系统生成的值为固定前缀加 8 位小写十六进制，创建后不应修改")
    private String id;

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 50, description = "标签名称")
    private String name;
}
