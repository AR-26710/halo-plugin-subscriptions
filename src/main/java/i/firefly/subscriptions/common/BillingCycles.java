package i.firefly.subscriptions.common;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 订阅周期展示辅助方法，供主题页面和 Finder 共用。
 *
 * @author firefly
 */
public final class BillingCycles {

    public static final String WEEKLY = "weekly";
    public static final String MONTHLY = "monthly";
    public static final String QUARTERLY = "quarterly";
    public static final String SEMI_ANNUAL = "semi_annual";
    public static final String YEARLY = "yearly";
    public static final String DAILY = "daily";
    public static final String CUSTOM = "custom";
    public static final String ONE_TIME = "one_time";
    public static final String USAGE_BASED = "usage_based";

    private static final double MONTHS_PER_YEAR = 12.0;
    private static final double WEEKS_PER_YEAR = 52.0;
    private static final double DAYS_PER_YEAR = 365.0;

    private static final Map<String, String> LABELS;

    static {
        var labels = new LinkedHashMap<String, String>();
        labels.put(WEEKLY, "每周");
        labels.put(MONTHLY, "每月");
        labels.put(QUARTERLY, "每季度");
        labels.put(SEMI_ANNUAL, "每半年");
        labels.put(YEARLY, "每年");
        labels.put(DAILY, "每日");
        labels.put(CUSTOM, "自定义周期");
        labels.put(ONE_TIME, "一次性付款");
        labels.put(USAGE_BASED, "按使用量计费");
        LABELS = Collections.unmodifiableMap(labels);
    }

    private BillingCycles() {}

    public static String label(String billingCycle) {
        if (billingCycle == null || billingCycle.isBlank()) {
            return "";
        }
        var code = billingCycle.trim().toLowerCase();
        return LABELS.getOrDefault(code, code);
    }

    public static String label(String billingCycle, Integer customInterval, String customIntervalUnit) {
        if (CUSTOM.equals(billingCycle) && customInterval != null && customInterval > 0) {
            var unitLabel = CustomIntervalUnits.label(customIntervalUnit);
            if (!unitLabel.isEmpty()) {
                return "每 " + customInterval + " " + unitLabel;
            }
        }
        return label(billingCycle);
    }

    public static Map<String, String> labels() {
        return LABELS;
    }

    /**
     * 计算从指定开始时间经过一个计费周期后的结束时间。
     *
     * <p>一次性、按使用量、不规则等无法推导固定时长的周期返回 {@code null}。
     *
     * @param start 周期开始时间
     * @param billingCycle 计费周期
     * @param customInterval 自定义周期数值
     * @param customIntervalUnit 自定义周期单位
     * @return 周期结束时间，无法推导时为 {@code null}
     */
    public static OffsetDateTime nextCycleEnd(
            OffsetDateTime start, String billingCycle, Integer customInterval, String customIntervalUnit) {
        if (start == null || billingCycle == null) {
            return null;
        }
        return switch (billingCycle) {
            case DAILY -> start.plusDays(1);
            case WEEKLY -> start.plusWeeks(1);
            case MONTHLY -> start.plusMonths(1);
            case QUARTERLY -> start.plusMonths(3);
            case SEMI_ANNUAL -> start.plusMonths(6);
            case YEARLY -> start.plusMonths(12);
            case CUSTOM -> customCycleEnd(start, customInterval, customIntervalUnit);
            default -> null;
        };
    }

    private static OffsetDateTime customCycleEnd(OffsetDateTime start, Integer interval, String unit) {
        if (interval == null || interval <= 0 || unit == null) {
            return null;
        }
        return switch (unit) {
            case CustomIntervalUnits.DAY -> start.plusDays(interval);
            case CustomIntervalUnits.WEEK -> start.plusWeeks(interval);
            case CustomIntervalUnits.MONTH -> start.plusMonths(interval);
            case CustomIntervalUnits.YEAR -> start.plusMonths(12L * interval);
            default -> null;
        };
    }

    /**
     * 将周期金额折算为月均花费；一次性、按量及无法确定的周期不参与折算。
     *
     * @param amount 周期金额
     * @param billingCycle 计费周期
     * @param customInterval 自定义周期数值
     * @param customIntervalUnit 自定义周期单位
     * @return 月均花费
     */
    public static double monthlyCost(
            Double amount, String billingCycle, Integer customInterval, String customIntervalUnit) {
        if (amount == null || billingCycle == null) {
            return 0;
        }
        return switch (billingCycle) {
            case WEEKLY -> amount * WEEKS_PER_YEAR / MONTHS_PER_YEAR;
            case MONTHLY -> amount;
            case QUARTERLY -> amount / 3;
            case SEMI_ANNUAL -> amount / 6;
            case YEARLY -> amount / MONTHS_PER_YEAR;
            case DAILY -> amount * DAYS_PER_YEAR / MONTHS_PER_YEAR;
            case CUSTOM -> customMonthlyCost(amount, customInterval, customIntervalUnit);
            default -> 0;
        };
    }

    private static double customMonthlyCost(double amount, Integer interval, String unit) {
        if (interval == null || interval <= 0 || unit == null) {
            return 0;
        }
        return switch (unit) {
            case CustomIntervalUnits.DAY -> amount * DAYS_PER_YEAR / (MONTHS_PER_YEAR * interval);
            case CustomIntervalUnits.WEEK -> amount * WEEKS_PER_YEAR / (MONTHS_PER_YEAR * interval);
            case CustomIntervalUnits.MONTH -> amount / interval;
            case CustomIntervalUnits.YEAR -> amount / (MONTHS_PER_YEAR * interval);
            default -> 0;
        };
    }
}
