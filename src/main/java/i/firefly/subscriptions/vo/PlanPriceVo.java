package i.firefly.subscriptions.vo;

import i.firefly.subscriptions.common.BillingCycles;
import i.firefly.subscriptions.common.CustomIntervalUnits;
import i.firefly.subscriptions.model.PlanPrice;
import java.util.Locale;
import lombok.Builder;
import lombok.Data;

/**
 * 主题端公开的套餐参考价格。
 *
 * <p>只暴露套餐模板中的参考价格与计费周期，不包含任何交易或账户信息。
 *
 * @author firefly
 */
@Data
@Builder
public class PlanPriceVo {

    private String billingCycle;

    private String billingCycleLabel;

    private Integer customInterval;

    private String customIntervalUnit;

    private String customIntervalUnitLabel;

    private Double standardPrice;

    /**
     * 将套餐价格转换为公开视图对象，标签使用源语言。
     *
     * @param price 套餐参考价格
     * @return 公开价格视图
     */
    public static PlanPriceVo from(PlanPrice price) {
        return from(price, null);
    }

    /**
     * 将套餐价格转换为公开视图对象，标签使用指定语言。
     *
     * @param price 套餐参考价格
     * @param locale 主题当前语言，{@code null} 表示源语言
     * @return 公开价格视图
     */
    public static PlanPriceVo from(PlanPrice price, Locale locale) {
        if (price == null) {
            return null;
        }
        return PlanPriceVo.builder()
                .billingCycle(price.getBillingCycle())
                .billingCycleLabel(BillingCycles.label(
                        locale, price.getBillingCycle(), price.getCustomInterval(), price.getCustomIntervalUnit()))
                .customInterval(price.getCustomInterval())
                .customIntervalUnit(price.getCustomIntervalUnit())
                .customIntervalUnitLabel(
                        CustomIntervalUnits.label(locale, price.getCustomIntervalUnit(), price.getCustomInterval()))
                .standardPrice(price.getStandardPrice())
                .build();
    }
}
