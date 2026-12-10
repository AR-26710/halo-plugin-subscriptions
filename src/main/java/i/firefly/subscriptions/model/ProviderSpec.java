package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 订阅服务供应商配置。
 *
 * @author firefly
 */
@Data
@Schema(name = "ProviderSpec")
public class ProviderSpec {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 100, description = "显示名称")
    private String displayName;

    @Schema(maxLength = 500, description = "官方网站或供应商管理页面")
    private String website;

    @Schema(maxLength = 500, description = "供应商图标图片地址")
    private String iconImage;

    @Schema(maxLength = 1000, description = "供应商描述")
    private String description;
}
