package i.firefly.subscriptions;

import i.firefly.subscriptions.model.AccountSpec;
import i.firefly.subscriptions.model.EntitlementPeriodSpec;
import i.firefly.subscriptions.model.Model;
import i.firefly.subscriptions.model.SubscriptionSpec;
import i.firefly.subscriptions.model.TransactionSpec;
import static org.assertj.core.api.Assertions.assertThat;

import i.firefly.subscriptions.model.Account;
import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.Transaction;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import run.halo.app.extension.Metadata;

/**
 * 订阅系统数据模型验收测试。
 *
 * <p>验证用户需求中的核心业务场景：动态价格、不规则续费、短期会员、促销会员、同账户多订阅等。
 *
 * @author firefly
 */
class SubscriptionModelAcceptanceTest {

    /**
     * 案例 A：连续三个月金额不同。
     *
     * <p>验证每次 Transaction 记录独立，金额和货币可以不同。
     */
    @Nested
    @DisplayName("案例 A：连续三个月金额不同")
    class CaseA_DifferentAmountsEachMonth {

        @Test
        @DisplayName("三笔交易独立保存，金额分别为 ¥20、¥25、¥18")
        void threeTransactionsWithDifferentAmounts() {
            // 第一次扣费 ¥20
            var tx1 = createTransaction("tx-month-1", "sub-netflix", 20.0, "CNY");
            tx1.getSpec().setTransactionTime(OffsetDateTime.parse("2026-01-05T10:00:00Z"));

            // 第二次扣费 ¥25（可能因为套餐涨价或汇率波动）
            var tx2 = createTransaction("tx-month-2", "sub-netflix", 25.0, "CNY");
            tx2.getSpec().setTransactionTime(OffsetDateTime.parse("2026-02-05T10:00:00Z"));

            // 第三次扣费 ¥18（可能因为优惠）
            var tx3 = createTransaction("tx-month-3", "sub-netflix", 18.0, "CNY");
            tx3.getSpec().setTransactionTime(OffsetDateTime.parse("2026-03-05T10:00:00Z"));

            // 验证每笔金额独立
            assertThat(tx1.getSpec().getActualAmount()).isEqualTo(20.0);
            assertThat(tx2.getSpec().getActualAmount()).isEqualTo(25.0);
            assertThat(tx3.getSpec().getActualAmount()).isEqualTo(18.0);

            // 验证三笔交易都属于同一订阅
            assertThat(tx1.getSpec().getSubscriptionId()).isEqualTo("sub-netflix");
            assertThat(tx2.getSpec().getSubscriptionId()).isEqualTo("sub-netflix");
            assertThat(tx3.getSpec().getSubscriptionId()).isEqualTo("sub-netflix");
        }

        @Test
        @DisplayName("不同货币的交易可以独立记录")
        void differentCurrenciesSupported() {
            // 人民币交易
            var tx1 = createTransaction("tx-cny", "sub-spotify", 15.0, "CNY");
            tx1.getSpec().setTransactionTime(OffsetDateTime.parse("2026-01-01T10:00:00Z"));

            // 美元交易（比如跨境购买）
            var tx2 = createTransaction("tx-usd", "sub-spotify", 9.99, "USD");
            tx2.getSpec().setTransactionTime(OffsetDateTime.parse("2026-02-01T10:00:00Z"));

            assertThat(tx1.getSpec().getCurrency()).isEqualTo("CNY");
            assertThat(tx1.getSpec().getActualAmount()).isEqualTo(15.0);

            assertThat(tx2.getSpec().getCurrency()).isEqualTo("USD");
            assertThat(tx2.getSpec().getActualAmount()).isEqualTo(9.99);
        }
    }

    /**
     * 案例 B：续费日期不固定。
     *
     * <p>验证系统不会强制修改不规则的续费日期。
     */
    @Nested
    @DisplayName("案例 B：续费日期不固定")
    class CaseB_IrregularRenewalDates {

        @Test
        @DisplayName("1月5日、2月7日、3月6日付款，系统保留原始日期")
        void preservesIrregularPaymentDates() {
            var tx1 = createTransaction("tx-1", "sub-example", 30.0, "CNY");
            tx1.getSpec().setTransactionTime(OffsetDateTime.parse("2026-01-05T10:00:00Z"));

            var tx2 = createTransaction("tx-2", "sub-example", 30.0, "CNY");
            tx2.getSpec().setTransactionTime(OffsetDateTime.parse("2026-02-07T10:00:00Z"));

            var tx3 = createTransaction("tx-3", "sub-example", 30.0, "CNY");
            tx3.getSpec().setTransactionTime(OffsetDateTime.parse("2026-03-06T10:00:00Z"));

            // 验证系统保留了原始日期，没有强制对齐到每月5日
            assertThat(tx1.getSpec().getTransactionTime().getDayOfMonth()).isEqualTo(5);
            assertThat(tx2.getSpec().getTransactionTime().getDayOfMonth()).isEqualTo(7);
            assertThat(tx3.getSpec().getTransactionTime().getDayOfMonth()).isEqualTo(6);

            // EntitlementPeriod 记录独立的权益时间
            var ep1 = createEntitlement("ep-1", "sub-example");
            ep1.getSpec().setStartDate(OffsetDateTime.parse("2026-01-05T10:00:00Z"));
            ep1.getSpec().setEndDate(OffsetDateTime.parse("2026-02-07T09:59:59Z"));

            var ep2 = createEntitlement("ep-2", "sub-example");
            ep2.getSpec().setStartDate(OffsetDateTime.parse("2026-02-07T10:00:00Z"));
            ep2.getSpec().setEndDate(OffsetDateTime.parse("2026-03-06T09:59:59Z"));

            // 验证权益周期也不规则，系统不会强制修正
            assertThat(ep1.getSpec().getStartDate().getDayOfMonth()).isEqualTo(5);
            assertThat(ep1.getSpec().getEndDate().getDayOfMonth()).isEqualTo(7);
            assertThat(ep2.getSpec().getStartDate().getDayOfMonth()).isEqualTo(7);
        }
    }

    /** 案例 C：短期会员 - ¥1 购买 7 天会员。 */
    @Nested
    @DisplayName("案例 C：短期会员")
    class CaseC_ShortTermMembership {

        @Test
        @DisplayName("¥1 购买 7 天会员，记录实际时间，不强制月付周期")
        void oneYuanSevenDayMembership() {
            var tx = createTransaction("tx-short-term", "sub-example", 1.0, "CNY");
            tx.getSpec().setTransactionType("charge");
            tx.getSpec().setPriceType("promotional");
            tx.getSpec().setTransactionTime(OffsetDateTime.parse("2026-03-15T10:00:00Z"));

            // 权益期限是固定的 7 天
            var ep = createEntitlement("ep-short-term", "sub-example");
            ep.getSpec().setPeriodType("promotional");
            ep.getSpec().setSource("promotion");
            ep.getSpec().setStartDate(OffsetDateTime.parse("2026-03-15T10:00:00Z"));
            ep.getSpec().setEndDate(OffsetDateTime.parse("2026-03-22T10:00:00Z"));
            ep.getSpec().setAutoRenew(false);

            // 验证 Transaction 正确记录
            assertThat(tx.getSpec().getActualAmount()).isEqualTo(1.0);
            assertThat(tx.getSpec().getCurrency()).isEqualTo("CNY");
            assertThat(tx.getSpec().getPriceType()).isEqualTo("promotional");

            // 验证 EntitlementPeriod 正确记录（7 天）
            assertThat(ep.getSpec().getStartDate()).isEqualTo(OffsetDateTime.parse("2026-03-15T10:00:00Z"));
            assertThat(ep.getSpec().getEndDate()).isEqualTo(OffsetDateTime.parse("2026-03-22T10:00:00Z"));

            // 计算权益天数（2026-03-15 到 2026-03-22 正好 7 天）
            var daysBetween = java.time.Duration.between(
                            ep.getSpec().getStartDate(), ep.getSpec().getEndDate())
                    .toDays();
            assertThat(daysBetween).isEqualTo(7);

            // 验证不是自动续费
            assertThat(ep.getSpec().getAutoRenew()).isFalse();
        }
    }

    /** 案例 D：试用自动转正式会员。 */
    @Nested
    @DisplayName("案例 D：试用自动转正式会员")
    class CaseD_TrialToPaidConversion {

        @Test
        @DisplayName("¥1 购买 7 天体验，到期自动扣款 ¥30，两次交易独立记录")
        void trialAutoConvertsToPaid() {
            // 第一次：¥1 体验 7 天
            var trialTx = createTransaction("tx-trial", "sub-example", 1.0, "CNY");
            trialTx.getSpec().setPriceType("trial");
            trialTx.getSpec().setTransactionType("charge");
            trialTx.getSpec().setTransactionTime(OffsetDateTime.parse("2026-03-01T10:00:00Z"));

            var trialEp = createEntitlement("ep-trial", "sub-example");
            trialEp.getSpec().setPeriodType("trial");
            trialEp.getSpec().setSource("trial_signup");
            trialEp.getSpec().setStartDate(OffsetDateTime.parse("2026-03-01T10:00:00Z"));
            trialEp.getSpec().setEndDate(OffsetDateTime.parse("2026-03-08T10:00:00Z"));
            trialEp.getSpec().setAutoRenew(true);

            // 第二次：自动扣款 ¥30（试用转正式）
            var paidTx = createTransaction("tx-paid", "sub-example", 30.0, "CNY");
            paidTx.getSpec().setPriceType("standard");
            paidTx.getSpec().setTransactionType("trial_conversion");
            paidTx.getSpec().setTransactionTime(OffsetDateTime.parse("2026-03-08T10:00:00Z"));

            var paidEp = createEntitlement("ep-paid", "sub-example");
            paidEp.getSpec().setPeriodType("regular");
            paidEp.getSpec().setSource("auto_renewal");
            paidEp.getSpec().setStartDate(OffsetDateTime.parse("2026-03-08T10:00:00Z"));
            paidEp.getSpec().setEndDate(OffsetDateTime.parse("2026-04-07T10:00:00Z"));
            paidEp.getSpec().setAutoRenew(true);

            // 验证两次交易金额和价格类型不同
            assertThat(trialTx.getSpec().getActualAmount()).isEqualTo(1.0);
            assertThat(trialTx.getSpec().getPriceType()).isEqualTo("trial");

            assertThat(paidTx.getSpec().getActualAmount()).isEqualTo(30.0);
            assertThat(paidTx.getSpec().getPriceType()).isEqualTo("standard");
            assertThat(paidTx.getSpec().getTransactionType()).isEqualTo("trial_conversion");

            // 验证两次权益期限独立
            var trialDays = java.time.Duration.between(
                            trialEp.getSpec().getStartDate(), trialEp.getSpec().getEndDate())
                    .toDays();
            var paidDays = java.time.Duration.between(
                            paidEp.getSpec().getStartDate(), paidEp.getSpec().getEndDate())
                    .toDays();

            assertThat(trialDays).isEqualTo(7);
            assertThat(paidDays).isEqualTo(30);
        }
    }

    /** 案例 E：同一账户多种会员。 */
    @Nested
    @DisplayName("案例 E：同一账户多种会员")
    class CaseE_MultipleSubscriptionsPerAccount {

        @Test
        @DisplayName("同一账户三条订阅，相互独立")
        void threeIndependentSubscriptions() {
            var account = new Account();
            var accountMeta = new Metadata();
            accountMeta.setName("account-family");
            account.setMetadata(accountMeta);
            var accountSpec = new AccountSpec();
            accountSpec.setName("家庭账户");
            accountSpec.setAccountIdentifier("family@example.com");
            accountSpec.setProviderId("provider-netflix");
            account.setSpec(accountSpec);

            // 订阅 1：Netflix 标准套餐
            var sub1 = createSubscription("sub-netflix-standard", "provider-netflix", "account-family");
            sub1.getSpec().setPlanId("plan-standard");

            // 订阅 2：Netflix 高级套餐
            var sub2 = createSubscription("sub-netflix-premium", "provider-netflix", "account-family");
            sub2.getSpec().setPlanId("plan-premium");

            // 订阅 3：Disney+
            var sub3 = createSubscription("sub-disney", "provider-disney", "account-family");
            sub3.getSpec().setPlanId("plan-disney-basic");

            // 验证三条订阅同属一个账户
            assertThat(sub1.getSpec().getAccountId()).isEqualTo("account-family");
            assertThat(sub2.getSpec().getAccountId()).isEqualTo("account-family");
            assertThat(sub3.getSpec().getAccountId()).isEqualTo("account-family");

            // 验证三条订阅各自关联独立的套餐模板
            assertThat(sub1.getSpec().getPlanId()).isEqualTo("plan-standard");
            assertThat(sub2.getSpec().getPlanId()).isEqualTo("plan-premium");
            assertThat(sub3.getSpec().getPlanId()).isEqualTo("plan-disney-basic");
        }
    }

    /** 案例 F：免费赠送权益。 */
    @Nested
    @DisplayName("案例 F：免费赠送权益")
    class CaseF_GiftedEntitlement {

        @Test
        @DisplayName("获得 30 天会员，没有实际付款，仍然记录有效期")
        void giftedEntitlementWithoutPayment() {
            // 赠送的 Transaction（金额为 0，类型为 gift）
            var giftTx = createTransaction("tx-gift", "sub-example", 0.0, "CNY");
            giftTx.getSpec().setTransactionType("gift");
            giftTx.getSpec().setPriceType("free");
            giftTx.getSpec().setTransactionTime(OffsetDateTime.parse("2026-03-20T10:00:00Z"));
            giftTx.getSpec().setStatus("completed");

            // 对应的权益周期（30 天）
            var ep = createEntitlement("ep-gift", "sub-example");
            ep.getSpec().setPeriodType("extension");
            ep.getSpec().setSource("gift");
            ep.getSpec().setStartDate(OffsetDateTime.parse("2026-03-20T10:00:00Z"));
            ep.getSpec().setEndDate(OffsetDateTime.parse("2026-04-19T10:00:00Z"));
            ep.getSpec().setStatus("active");

            // 验证没有实际付款
            assertThat(giftTx.getSpec().getActualAmount()).isEqualTo(0.0);
            assertThat(giftTx.getSpec().getTransactionType()).isEqualTo("gift");
            assertThat(giftTx.getSpec().getPriceType()).isEqualTo("free");

            // 验证权益周期正确记录
            var days = java.time.Duration.between(
                            ep.getSpec().getStartDate(), ep.getSpec().getEndDate())
                    .toDays();
            assertThat(days).isEqualTo(30);
            assertThat(ep.getSpec().getStatus()).isEqualTo("active");
            assertThat(ep.getSpec().getPeriodType()).isEqualTo("extension");
        }
    }

    /** 案例 G：退款。 */
    @Nested
    @DisplayName("案例 G：退款")
    class CaseG_Refund {

        @Test
        @DisplayName("原始支付 ¥30，后续退款 ¥10，保留原始交易并记录退款")
        void partialRefundPreservesOriginal() {
            // 原始支付
            var originalTx = createTransaction("tx-original", "sub-example", 30.0, "CNY");
            originalTx.getSpec().setTransactionType("charge");
            originalTx.getSpec().setTransactionTime(OffsetDateTime.parse("2026-03-01T10:00:00Z"));
            originalTx.getSpec().setStatus("completed");

            // 部分退款
            var refundTx = createTransaction("tx-refund", "sub-example", -10.0, "CNY");
            refundTx.getSpec().setTransactionType("partial_refund");
            refundTx.getSpec().setTransactionTime(OffsetDateTime.parse("2026-03-10T10:00:00Z"));
            refundTx.getSpec().setStatus("completed");
            refundTx.getSpec().setDescription("不满意退款 ¥10");

            // 验证原始交易保留
            assertThat(originalTx.getSpec().getActualAmount()).isEqualTo(30.0);
            assertThat(originalTx.getSpec().getStatus()).isEqualTo("completed");

            // 验证退款作为独立交易记录
            assertThat(refundTx.getSpec().getActualAmount()).isEqualTo(-10.0);
            assertThat(refundTx.getSpec().getTransactionType()).isEqualTo("partial_refund");

            // 验证净收入 = 30 - 10 = 20
            double netAmount =
                    originalTx.getSpec().getActualAmount() + refundTx.getSpec().getActualAmount();
            assertThat(netAmount).isEqualTo(20.0);
        }

        @Test
        @DisplayName("全额退款也作为独立交易记录，不删除原始交易")
        void fullRefundAlsoIndependent() {
            var originalTx = createTransaction("tx-original", "sub-example", 30.0, "CNY");
            originalTx.getSpec().setTransactionType("charge");
            originalTx.getSpec().setStatus("completed");

            var refundTx = createTransaction("tx-full-refund", "sub-example", -30.0, "CNY");
            refundTx.getSpec().setTransactionType("refund");
            refundTx.getSpec().setStatus("completed");

            // 原始交易仍然存在
            assertThat(originalTx.getSpec().getActualAmount()).isEqualTo(30.0);
            assertThat(originalTx.getSpec().getTransactionType()).isEqualTo("charge");

            // 退款交易独立记录
            assertThat(refundTx.getSpec().getActualAmount()).isEqualTo(-30.0);
            assertThat(refundTx.getSpec().getTransactionType()).isEqualTo("refund");
        }
    }

    // ==================== 辅助方法 ====================

    private Transaction createTransaction(String name, String subscriptionId, Double amount, String currency) {
        var tx = new Transaction();
        var meta = new Metadata();
        meta.setName(name);
        tx.setMetadata(meta);
        var spec = new TransactionSpec();
        spec.setName(name);
        spec.setSubscriptionId(subscriptionId);
        spec.setActualAmount(amount);
        spec.setCurrency(currency);
        spec.setOriginalAmount(amount);
        tx.setSpec(spec);
        return tx;
    }

    private EntitlementPeriod createEntitlement(String name, String subscriptionId) {
        var ep = new EntitlementPeriod();
        var meta = new Metadata();
        meta.setName(name);
        ep.setMetadata(meta);
        var spec = new EntitlementPeriodSpec();
        spec.setName(name);
        spec.setSubscriptionId(subscriptionId);
        ep.setSpec(spec);
        return ep;
    }

    private Subscription createSubscription(String name, String providerId, String accountId) {
        var sub = new Subscription();
        var meta = new Metadata();
        meta.setName(name);
        sub.setMetadata(meta);
        var spec = new SubscriptionSpec();
        spec.setProviderId(providerId);
        spec.setAccountId(accountId);
        sub.setSpec(spec);
        return sub;
    }
}
