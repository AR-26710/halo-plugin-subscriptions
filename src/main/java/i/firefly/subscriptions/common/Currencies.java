package i.firefly.subscriptions.common;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 币种定义与展示辅助方法，供控制台模型、主题页面和 Finder 共用。
 *
 * <p>币种使用 ISO 4217 代码存储，未填写或未知值统一回退到 {@link #DEFAULT}。
 *
 * @author firefly
 */
public final class Currencies {

    /** 历史记录没有币种字段时使用的默认币种。 */
    public static final String DEFAULT = "CNY";

    private static final Map<String, String> LABELS;

    private static final Map<String, String> SYMBOLS;

    static {
        var labels = new LinkedHashMap<String, String>();
        labels.put("CNY", "人民币");
        labels.put("USD", "美元");
        labels.put("EUR", "欧元");
        labels.put("GBP", "英镑");
        labels.put("JPY", "日元");
        labels.put("HKD", "港元");
        labels.put("KRW", "韩元");
        labels.put("SGD", "新加坡元");
        labels.put("AUD", "澳元");
        labels.put("CAD", "加元");
        labels.put("TWD", "新台币");
        LABELS = Collections.unmodifiableMap(labels);

        var symbols = new LinkedHashMap<String, String>();
        symbols.put("CNY", "¥");
        symbols.put("USD", "$");
        symbols.put("EUR", "€");
        symbols.put("GBP", "£");
        symbols.put("JPY", "JP¥");
        symbols.put("HKD", "HK$");
        symbols.put("KRW", "₩");
        symbols.put("SGD", "S$");
        symbols.put("AUD", "A$");
        symbols.put("CAD", "C$");
        symbols.put("TWD", "NT$");
        SYMBOLS = Collections.unmodifiableMap(symbols);
    }

    private Currencies() {}

    /**
     * 规范化币种代码：去除首尾空白并转为大写，空白或未知值回退到默认币种。
     *
     * @param currency 币种代码
     * @return 可用的币种代码
     */
    public static String normalize(String currency) {
        if (currency == null || currency.isBlank()) {
            return DEFAULT;
        }
        var code = currency.trim().toUpperCase();
        return LABELS.containsKey(code) ? code : DEFAULT;
    }

    /**
     * 获取币种中文标签，未知币种回退到默认币种标签。
     *
     * @param currency 币种代码
     * @return 中文标签
     */
    public static String label(String currency) {
        return LABELS.get(normalize(currency));
    }

    /**
     * 获取币种展示符号，未知币种回退到默认币种符号。
     *
     * @param currency 币种代码
     * @return 币种符号
     */
    public static String symbol(String currency) {
        return SYMBOLS.get(normalize(currency));
    }

    /**
     * 获取币种在选项列表中的顺序，未知币种排在最后。
     *
     * @param currency 币种代码
     * @return 从 0 开始的顺序值
     */
    public static int order(String currency) {
        var code = normalize(currency);
        var index = 0;
        for (var supported : LABELS.keySet()) {
            if (supported.equals(code)) {
                return index;
            }
            index++;
        }
        return Integer.MAX_VALUE;
    }

    /**
     * 支持的全部币种代码，顺序稳定。
     *
     * @return 只读的币种代码列表
     */
    public static List<String> codes() {
        return List.copyOf(LABELS.keySet());
    }

    /**
     * 全部币种标签，键为币种代码。
     *
     * @return 只读的币种标签映射
     */
    public static Map<String, String> labels() {
        return LABELS;
    }

    /**
     * 全部币种符号，键为币种代码。
     *
     * @return 只读的币种符号映射
     */
    public static Map<String, String> symbols() {
        return SYMBOLS;
    }
}
