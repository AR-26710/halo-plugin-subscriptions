package i.firefly.subscriptions.service;

import static i.firefly.subscriptions.endpoint.ConsoleDtos.UpcomingItem;

import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.EntitlementPeriodSpec;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.util.StringUtils;

/**
 * 权益周期时间相关统计的纯计算逻辑。
 *
 * <p>负责推导展示状态、统计生效周期数量以及生成未来待处理事项，不访问扩展客户端。
 *
 * @author firefly
 */
final class UpcomingAnalysis {

    static final int UPCOMING_DAYS = 30;

    private static final String STATUS_ACTIVE = "active";

    private static final String STATUS_PENDING = "pending";

    private static final String STATUS_EXPIRED = "expired";

    private static final String STATUS_REVOKED = "revoked";

    private UpcomingAnalysis() {}

    /** 汇总未来指定天数内的续费与到期事项。 */
    static List<UpcomingItem> upcomingItems(List<EntitlementPeriod> periods, int days, OffsetDateTime now) {
        var start = now.toInstant().toEpochMilli();
        var end = start + Math.max(0, days) * Duration.ofDays(1).toMillis();
        var items = new ArrayList<UpcomingItem>();
        for (var period : periods) {
            var spec = period.getSpec();
            if (spec == null || StringUtils.hasText(spec.getParentPeriodId())) {
                continue;
            }
            var status = effectiveStatus(spec, now);
            if (STATUS_EXPIRED.equals(status) || STATUS_REVOKED.equals(status)) {
                continue;
            }
            addUpcoming(
                    items,
                    period,
                    "renewal",
                    spec.getNextBillingDate(),
                    now,
                    start,
                    end,
                    spec.getEstimatedNextBillingAmount(),
                    spec.getEstimatedNextBillingCurrency());
            addUpcoming(items, period, "expiry", spec.getEndDate(), now, start, end, null, null);
        }
        return items.stream()
                .sorted(Comparator.comparingLong(UpcomingItem::timestamp).thenComparing(UpcomingItem::key))
                .toList();
    }

    /** 统计当前生效的权益周期数量。 */
    static int countActivePeriods(List<EntitlementPeriod> periods, OffsetDateTime now) {
        return (int) periods.stream()
                .filter(period -> period.getSpec() != null)
                .filter(period -> STATUS_ACTIVE.equals(effectiveStatus(period.getSpec(), now)))
                .count();
    }

    /** 按有效期推导展示状态：已撤销保持原状态，未开始视为待生效，已结束视为已过期。 */
    static String effectiveStatus(EntitlementPeriodSpec spec, OffsetDateTime now) {
        var status = spec.getStatus();
        if (!StringUtils.hasText(status)) {
            return STATUS_ACTIVE;
        }
        if (STATUS_REVOKED.equals(status)) {
            return status;
        }
        var start = spec.getStartDate();
        var end = spec.getEndDate();
        if (start == null && end == null) {
            return status;
        }
        if (start != null && now.isBefore(start)) {
            return STATUS_PENDING;
        }
        if (end != null && now.isAfter(end)) {
            return STATUS_EXPIRED;
        }
        return status;
    }

    private static void addUpcoming(
            List<UpcomingItem> items,
            EntitlementPeriod period,
            String kind,
            OffsetDateTime date,
            OffsetDateTime now,
            long start,
            long end,
            Double amount,
            String currency) {
        if (date == null) {
            return;
        }
        var timestamp = date.toInstant().toEpochMilli();
        if (timestamp < start || timestamp > end) {
            return;
        }
        var daysLeft = (int) Math.max(
                0,
                Math.ceil((timestamp - now.toInstant().toEpochMilli())
                        / (double) Duration.ofDays(1).toMillis()));
        items.add(new UpcomingItem(
                period.getMetadata().getName() + "-" + kind,
                period.getSpec().getName(),
                period.getSpec().getSubscriptionId(),
                null, // subscriptionName 由调用方 enrich
                period.getSpec().getPlanId(),
                kind,
                date.toString(),
                timestamp,
                daysLeft,
                amount,
                currency,
                period.getSpec().getProviderId(),
                null, // providerName 由调用方 enrich
                period.getSpec().getAccountId(),
                null)); // accountName 由调用方 enrich
    }
}
