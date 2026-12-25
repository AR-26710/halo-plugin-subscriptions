package i.firefly.subscriptions.vo;

import i.firefly.subscriptions.common.Currencies;
import i.firefly.subscriptions.common.LocalTimes;
import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.EntitlementPeriodSpec;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.Locale;
import lombok.Builder;
import lombok.Data;
import org.springframework.util.StringUtils;

/**
 * 主题端公开的权益周期信息。
 *
 * <p>只暴露展示所需的权益时间、状态与预计续费信息，不包含交易、账户、付款或备注等内部字段。
 *
 * @author firefly
 */
@Data
@Builder
public class EntitlementPeriodVo {

    public static final String STATUS_PENDING = "pending";

    public static final String STATUS_ACTIVE = "active";

    public static final String STATUS_EXPIRED = "expired";

    public static final String STATUS_REVOKED = "revoked";

    public static final String STATUS_PAUSED = "paused";

    private String id;

    private String name;

    private String status;

    private String periodType;

    private String source;

    /**
     * 是否为随附会员自动生成的权益周期。
     *
     * <p>随附会员由主套餐开通时自动创建，主题可据此展示「随附」标签。
     */
    private Boolean included;

    private OffsetDateTime startDate;

    private OffsetDateTime endDate;

    private Boolean autoRenew;

    private OffsetDateTime nextBillingDate;

    private Double estimatedNextBillingAmount;

    private String estimatedNextBillingCurrency;

    private String estimatedNextBillingCurrencyLabel;

    private String membershipTier;

    /**
     * 将权益周期转换为公开视图，状态按当前时间实时推导，标签使用源语言。
     *
     * @param period 权益周期
     * @param now 当前时间
     * @return 公开权益视图，{@code period} 为空或缺少 spec 时返回 {@code null}
     */
    public static EntitlementPeriodVo from(EntitlementPeriod period, OffsetDateTime now) {
        return from(period, now, null);
    }

    /**
     * 将权益周期转换为公开视图，状态按当前时间实时推导，标签使用指定语言。
     *
     * @param period 权益周期
     * @param now 当前时间
     * @param locale 主题当前语言，{@code null} 表示源语言
     * @return 公开权益视图，{@code period} 为空或缺少 spec 时返回 {@code null}
     */
    public static EntitlementPeriodVo from(EntitlementPeriod period, OffsetDateTime now, Locale locale) {
        if (period == null || period.getSpec() == null) {
            return null;
        }
        var spec = period.getSpec();
        var currency = spec.getEstimatedNextBillingCurrency();
        return EntitlementPeriodVo.builder()
                .id(period.getMetadata() == null ? null : period.getMetadata().getName())
                .name(spec.getName())
                .status(effectiveStatus(spec, now))
                .periodType(spec.getPeriodType())
                .source(spec.getSource())
                .included(StringUtils.hasText(spec.getParentPeriodId()))
                .startDate(LocalTimes.local(spec.getStartDate()))
                .endDate(LocalTimes.local(spec.getEndDate()))
                .autoRenew(spec.getAutoRenew())
                .nextBillingDate(LocalTimes.local(spec.getNextBillingDate()))
                .estimatedNextBillingAmount(spec.getEstimatedNextBillingAmount())
                .estimatedNextBillingCurrency(currency)
                .estimatedNextBillingCurrencyLabel(
                        StringUtils.hasText(currency) ? Currencies.label(locale, currency) : null)
                .membershipTier(spec.getMembershipTier())
                .build();
    }

    /**
     * 从同一订阅的权益周期中选择当前应展示的一条。
     *
     * <p>优先选择处于有效期内的生效/暂停周期，其次是尚未开始的待生效周期；没有可用周期时按开始时间取最新一条， 保证订阅详情仍有历史权益可展示。
     *
     * @param periods 同一订阅的权益周期
     * @param now 当前时间
     * @return 选中周期，无可用周期时返回 {@code null}
     */
    static EntitlementPeriod selectCurrent(Collection<EntitlementPeriod> periods, OffsetDateTime now) {
        if (periods == null || periods.isEmpty()) {
            return null;
        }
        var order = Comparator.comparingInt((EntitlementPeriod period) -> rank(period, now))
                .thenComparing(
                        period -> period.getSpec().getStartDate(), Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(
                        period -> period.getSpec().getEndDate(), Comparator.nullsFirst(Comparator.naturalOrder()));
        return periods.stream()
                .filter(period -> period != null && period.getSpec() != null)
                .max(order)
                .orElse(null);
    }

    /**
     * 按有效期推导展示状态：已撤销保持原状态，未开始视为待生效，已结束视为已过期。
     *
     * @param spec 权益周期数据
     * @param now 当前时间
     * @return 展示状态
     */
    static String effectiveStatus(EntitlementPeriodSpec spec, OffsetDateTime now) {
        if (spec == null) {
            return null;
        }
        var status = spec.getStatus();
        if (STATUS_REVOKED.equals(status)) {
            return status;
        }
        if (spec.getStartDate() != null && now.isBefore(spec.getStartDate())) {
            return STATUS_PENDING;
        }
        if (spec.getEndDate() != null && now.isAfter(spec.getEndDate())) {
            return STATUS_EXPIRED;
        }
        return status;
    }

    private static int rank(EntitlementPeriod period, OffsetDateTime now) {
        var status = effectiveStatus(period.getSpec(), now);
        if (STATUS_ACTIVE.equals(status) || STATUS_PAUSED.equals(status)) {
            return 2;
        }
        return STATUS_PENDING.equals(status) ? 1 : 0;
    }
}
