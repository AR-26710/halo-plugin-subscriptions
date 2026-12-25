package i.firefly.subscriptions.common;

import java.util.Locale;
import java.util.Map;

/**
 * 自定义计费周期单位。
 *
 * @author firefly
 */
public final class CustomIntervalUnits {

    public static final String DAY = "day";
    public static final String WEEK = "week";
    public static final String MONTH = "month";
    public static final String YEAR = "year";

    private static final Map<String, String> MESSAGE_KEYS = Map.of(
            DAY, "billingCycle.unit.day",
            WEEK, "billingCycle.unit.week",
            MONTH, "billingCycle.unit.month",
            YEAR, "billingCycle.unit.year");

    private CustomIntervalUnits() {}

    public static String label(String unit) {
        return label(null, unit, null);
    }

    public static String label(Locale locale, String unit) {
        return label(locale, unit, null);
    }

    /**
     * 获取指定语言下的周期单位标签，未知单位回退到原始代码。
     *
     * @param locale 目标语言，{@code null} 表示源语言
     * @param unit 周期单位
     * @param interval 周期数值，用于按语言处理单复数，可为 {@code null}
     * @return 本地化标签
     */
    public static String label(Locale locale, String unit, Integer interval) {
        if (unit == null || unit.isBlank()) {
            return "";
        }
        var code = unit.trim().toLowerCase();
        var key = MESSAGE_KEYS.get(code);
        if (key == null) {
            return code;
        }
        var pattern = Messages.find(locale, key);
        if (pattern == null) {
            return code;
        }
        return Messages.format(locale, pattern, interval == null ? 1 : interval);
    }
}
