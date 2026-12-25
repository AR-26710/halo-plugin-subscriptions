package i.firefly.subscriptions.common;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 主题端展示文案的本地化支持。
 *
 * <p>文案存放在 {@code i18n/messages*.properties} 中，默认文件为源语言（简体中文），按主题当前语言加载对应的语言文件。 目标语言没有对应文件时回退到默认文件，文案缺失时由调用方决定兜底值。
 *
 * @author firefly
 */
public final class Messages {

    private static final String BASENAME = "i18n.messages";

    /**
     * 禁用 JVM 默认语言回退：目标语言没有对应文件时只回退到默认文件（源语言）。
     *
     * <p>否则运行环境的默认语言会影响结果，同一份数据在不同服务器上会得到不同语言的标签。
     */
    private static final ResourceBundle.Control CONTROL =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_DEFAULT);

    private static final Map<String, ResourceBundle> CACHE = new ConcurrentHashMap<>();

    private Messages() {}

    /**
     * 查找指定语言下的文案模板。
     *
     * @param locale 目标语言，{@code null} 表示源语言
     * @param key 文案键
     * @return 文案模板，缺失时返回 {@code null}
     */
    public static String find(Locale locale, String key) {
        try {
            return bundle(locale).getString(key);
        } catch (MissingResourceException e) {
            return null;
        }
    }

    /**
     * 查找并格式化文案，缺失时返回文案键本身。
     *
     * @param locale 目标语言，{@code null} 表示源语言
     * @param key 文案键
     * @param args 占位符参数
     * @return 本地化文案
     */
    public static String get(Locale locale, String key, Object... args) {
        var pattern = find(locale, key);
        return pattern == null ? key : format(locale, pattern, args);
    }

    /**
     * 按目标语言的数字格式填充文案模板中的占位符。
     *
     * @param locale 目标语言，{@code null} 表示源语言
     * @param pattern 文案模板
     * @param args 占位符参数
     * @return 格式化后的文案
     */
    public static String format(Locale locale, String pattern, Object... args) {
        if (args == null || args.length == 0) {
            return pattern;
        }
        return new MessageFormat(pattern, locale == null ? Locale.ROOT : locale).format(args);
    }

    private static ResourceBundle bundle(Locale locale) {
        var effective = locale == null ? Locale.ROOT : locale;
        return CACHE.computeIfAbsent(
                effective.toLanguageTag(),
                tag -> ResourceBundle.getBundle(BASENAME, effective, Messages.class.getClassLoader(), CONTROL));
    }
}
