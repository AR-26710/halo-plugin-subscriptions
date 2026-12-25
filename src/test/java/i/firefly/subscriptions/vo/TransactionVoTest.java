package i.firefly.subscriptions.vo;

import static org.assertj.core.api.Assertions.assertThat;

import i.firefly.subscriptions.model.Transaction;
import i.firefly.subscriptions.model.TransactionSpec;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import run.halo.app.extension.Metadata;

class TransactionVoTest {

    @Test
    void fromCopiesPublicPaymentFields() {
        var metadata = new Metadata();
        metadata.setName("tx-1");

        var spec = new TransactionSpec();
        spec.setName("Netflix 月费");
        spec.setTransactionType("charge");
        spec.setPriceType("promotional");
        spec.setOriginalAmount(12.00);
        spec.setActualAmount(9.90);
        spec.setDiscountAmount(2.10);
        spec.setDiscountDescription("首月优惠");
        spec.setCurrency("usd");
        spec.setTransactionTime(OffsetDateTime.parse("2026-01-05T10:00:00Z"));
        spec.setStatus("completed");

        var transaction = new Transaction();
        transaction.setMetadata(metadata);
        transaction.setSpec(spec);

        var vo = TransactionVo.from(transaction);

        assertThat(vo.getId()).isEqualTo("tx-1");
        assertThat(vo.getName()).isEqualTo("Netflix 月费");
        assertThat(vo.getOriginalAmount()).isEqualTo(12.00);
        assertThat(vo.getActualAmount()).isEqualTo(9.90);
        assertThat(vo.getPaidAmount()).isEqualTo(9.90);
        assertThat(vo.getCurrency()).isEqualTo("USD");
        assertThat(vo.getCurrencySymbol()).isEqualTo("$");
        assertThat(vo.getTransactionTime().toInstant()).isEqualTo(Instant.parse("2026-01-05T10:00:00Z"));
        assertThat(vo.getTransactionTime().getOffset())
                .isEqualTo(ZoneId.systemDefault().getRules().getOffset(Instant.parse("2026-01-05T10:00:00Z")));
        assertThat(vo.getStatus()).isEqualTo("completed");
        assertThat(TransactionVo.from(transaction, Locale.ENGLISH).getCurrencyLabel())
                .isEqualTo("US Dollar");
    }

    @Test
    void paidAmountFallsBackToOriginalAmount() {
        var spec = new TransactionSpec();
        spec.setName("退款");
        spec.setOriginalAmount(30.0);
        spec.setCurrency("CNY");

        var transaction = new Transaction();
        transaction.setSpec(spec);

        var vo = TransactionVo.from(transaction);

        assertThat(vo.getActualAmount()).isNull();
        assertThat(vo.getPaidAmount()).isEqualTo(30.0);
        assertThat(vo.getId()).isNull();
    }

    @Test
    void fromHandlesMissingSpec() {
        assertThat(TransactionVo.from(new Transaction())).isNull();
        assertThat(TransactionVo.from(null)).isNull();
    }
}
