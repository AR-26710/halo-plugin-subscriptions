package i.firefly.subscriptions.common;

import static org.assertj.core.api.Assertions.assertThat;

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
}
