package i.firefly.subscriptions.common;

import java.util.Collections;
import java.util.LinkedHashMap;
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

    private static final Map<String, String> LABELS;

    static {
        var labels = new LinkedHashMap<String, String>();
        labels.put(DAY, "天");
        labels.put(WEEK, "周");
        labels.put(MONTH, "个月");
        labels.put(YEAR, "年");
        LABELS = Collections.unmodifiableMap(labels);
    }

    private CustomIntervalUnits() {}

    public static String label(String unit) {
        if (unit == null || unit.isBlank()) {
            return "";
        }
        var code = unit.trim().toLowerCase();
        return LABELS.getOrDefault(code, code);
    }

    public static Map<String, String> labels() {
        return LABELS;
    }
}
