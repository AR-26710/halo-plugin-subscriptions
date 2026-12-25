package i.firefly.subscriptions.theme;

import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.vo.SubscriptionVo;
import i.firefly.subscriptions.vo.TransactionVo;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.util.StringUtils;
import run.halo.app.extension.GroupVersionKind;
import run.halo.app.extension.ListResult;
import run.halo.app.extension.Ref;
import run.halo.app.theme.router.ModelConst;

/**
 * 主题端订阅页面的只读模型：负责模板变量装配。
 *
 * @author firefly
 */
public final class SubscriptionPageModel {

    /** 列表模板名，主题需提供同名模板。 */
    public static final String TEMPLATE_NAME = "subscriptions";

    /** 详情模板名，主题需提供同名模板。 */
    public static final String DETAIL_TEMPLATE_NAME = "subscription";

    private static final String TEMPLATE_ID_PREFIX = "plugin:plugin-subscriptions:";

    private SubscriptionPageModel() {}

    /**
     * 构建列表页模板变量。
     *
     * @param result 分页订阅记录
     * @return 模板变量表
     */
    public static Map<String, Object> listModel(ListResult<SubscriptionVo> result) {
        var model = new HashMap<String, Object>();
        model.put("subscriptions", result.getItems());
        model.put("subscriptionPage", result);
        model.put("total", result.getTotal());
        model.put("page", result.getPage());
        model.put("size", result.getSize());
        model.put("totalPages", result.getTotalPages());
        model.put("hasPrevious", result.hasPrevious());
        model.put("hasNext", result.hasNext());
        model.put(ModelConst.TEMPLATE_ID, TEMPLATE_ID_PREFIX + TEMPLATE_NAME);
        return model;
    }

    /**
     * 构建详情页模板变量。
     *
     * @param subscription 订阅记录视图
     * @param transactions 该订阅已结算的实际支付交易，可为 {@code null}
     * @return 模板变量表
     */
    public static Map<String, Object> detailModel(SubscriptionVo subscription, List<TransactionVo> transactions) {
        var model = new HashMap<String, Object>();
        model.put("subscription", subscription);
        model.put("transactions", transactions == null ? List.of() : transactions);
        model.put(ModelConst.TEMPLATE_ID, TEMPLATE_ID_PREFIX + DETAIL_TEMPLATE_NAME);
        if (subscription != null && StringUtils.hasText(subscription.getId())) {
            model.put(
                    ModelConst.RESOURCE_REFERENCE,
                    Ref.of(subscription.getId(), GroupVersionKind.fromExtension(Subscription.class)));
        }
        return model;
    }
}
