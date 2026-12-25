package i.firefly.subscriptions.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.api.Test;

class CurrenciesTest {

    @Test
    void normalizesCurrencyCodesAndFallsBackToDefault() {
        assertThat(Currencies.normalize(" usd ")).isEqualTo("USD");
        assertThat(Currencies.normalize(null)).isEqualTo("CNY");
        assertThat(Currencies.normalize("")).isEqualTo("CNY");
        assertThat(Currencies.normalize("XYZ")).isEqualTo("CNY");
    }

    @Test
    void exposesStableLabelsSymbolsAndOrder() {
        assertThat(Currencies.label("CNY")).isEqualTo("人民币");
        assertThat(Currencies.label("jpy")).isEqualTo("日元");
        assertThat(Currencies.symbol("USD")).isEqualTo("$");
        assertThat(Currencies.symbol("EUR")).isEqualTo("€");
        assertThat(Currencies.symbol(null)).isEqualTo("¥");
        assertThat(Currencies.order("CNY")).isZero();
        assertThat(Currencies.order("USD")).isGreaterThan(Currencies.order("CNY"));
        assertThat(Currencies.codes()).startsWith("CNY", "USD").contains("TWD");
    }

    @Test
    void labelsFollowRequestedLocale() {
        assertThat(Currencies.label(Locale.SIMPLIFIED_CHINESE, "usd")).isEqualTo("美元");
        assertThat(Currencies.label(Locale.ENGLISH, "CNY")).isEqualTo("Chinese Yuan");
        assertThat(Currencies.label(Locale.ENGLISH, "usd")).isEqualTo("US Dollar");
        assertThat(Currencies.label(Locale.ENGLISH, "XYZ")).isEqualTo("Chinese Yuan");
        // 未提供文案的语言回退到源语言，不受运行环境默认语言影响
        assertThat(Currencies.label(Locale.FRENCH, "usd")).isEqualTo("美元");
    }
}
