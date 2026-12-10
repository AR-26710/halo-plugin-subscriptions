package i.firefly.subscriptions.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Data;

/**
 * 平台账户数据结构。
 *
 * @author firefly
 */
@Data
@Schema(name = "AccountSpec")
public class AccountSpec {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 100, description = "账户显示名称")
    private String name;

    @Schema(maxLength = 100, description = "供应商资源名称，对应 Provider metadata.name")
    private String providerId;

    @Schema(maxLength = 200, description = "平台账户标识，如邮箱、手机号、用户名或用户 ID")
    private String accountIdentifier;

    @Schema(maxLength = 500, description = "账户头像图片地址")
    private String avatarImage;

    @Schema(maxLength = 500, description = "账户个人主页或用户页面链接")
    private String profileUrl;

    @Schema(maxLength = 1000, description = "账户描述或备注")
    private String description;

    @Schema(maxLength = 64, description = "默认付款方式，对应 PaymentMethod spec.id")
    private String defaultPaymentMethod;

    @Schema(maxLength = 200, description = "默认付款账户备注")
    private String defaultPaymentAccount;

    @Schema(maxLength = 64, defaultValue = "CNY", description = "默认币种")
    private String defaultCurrency = "CNY";

    @Schema(description = "账户标签列表")
    private List<String> tags;

    @Schema(maxLength = 2000, description = "用户备注")
    private String notes;
}
