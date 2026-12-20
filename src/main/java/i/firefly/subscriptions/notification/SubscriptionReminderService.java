package i.firefly.subscriptions.notification;

import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.Provider;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.notification.Reason;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.notification.NotificationReasonEmitter;
import run.halo.app.notification.UserIdentity;
import run.halo.app.plugin.ReactiveSettingFetcher;

/**
 * 扫描权益周期并在到期、续费前发送通知。
 *
 * <p>通知通过 Halo 通知系统发送：只有订阅了对应事件类型（ReasonType）的用户才会收到。提醒发出后会在权益周期上写入标记，避免同一周期重复提醒； 当周期时间被修改（例如续费后顺延）时，标记不再匹配，可再次提醒。
 *
 * @author firefly
 */
@Component
@Slf4j
public class SubscriptionReminderService {

    static final String SETTING_GROUP = "notification";

    static final String EXPIRY_REASON_TYPE = "plugin-subscriptions-period-expiring";

    static final String RENEWAL_REASON_TYPE = "plugin-subscriptions-period-renewal-due";

    static final String EXPIRY_REMINDER_ANNOTATION = "subscriptions.plugin.firefly.i/expiry-reminder-for";

    static final String RENEWAL_REMINDER_ANNOTATION = "subscriptions.plugin.firefly.i/renewal-reminder-for";

    static final int DEFAULT_EXPIRY_ADVANCE_DAYS = 7;

    static final int DEFAULT_RENEWAL_ADVANCE_DAYS = 3;

    private static final String STATUS_EXPIRED = "expired";

    private static final String STATUS_REVOKED = "revoked";

    private static final String ENTITLEMENT_PERIOD_API_VERSION = "subscription.plugin.firefly.i/v1alpha1";

    private static final String SYSTEM_AUTHOR = "system";

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ReactiveExtensionClient client;

    private final NotificationReasonEmitter notificationReasonEmitter;

    private final ReactiveSettingFetcher settingFetcher;

    private final ReminderNotificationSubscriptionManager subscriptionManager;

    public SubscriptionReminderService(
            ReactiveExtensionClient client,
            NotificationReasonEmitter notificationReasonEmitter,
            ReactiveSettingFetcher settingFetcher,
            ReminderNotificationSubscriptionManager subscriptionManager) {
        this.client = client;
        this.notificationReasonEmitter = notificationReasonEmitter;
        this.settingFetcher = settingFetcher;
        this.subscriptionManager = subscriptionManager;
    }

    /**
     * 扫描所有权益周期，对进入提醒窗口且尚未提醒的周期发送通知。
     *
     * <p>发送前会先按插件设置同步接收人订阅，仅当设置启用且存在有效接收人时才会继续。
     *
     * @return 已发送提醒的权益周期
     */
    public Flux<Void> remindUpcomingPeriods() {
        return subscriptionManager
                .reconcile()
                .filter(Boolean::booleanValue)
                .flatMapMany(ignored -> settingFetcher
                        .fetch(SETTING_GROUP, ReminderSetting.class)
                        .defaultIfEmpty(ReminderSetting.defaults())
                        .flatMapMany(setting -> {
                            if (!setting.enabledOrDefault()) {
                                return Flux.empty();
                            }
                            var now = OffsetDateTime.now();
                            return client.listAll(EntitlementPeriod.class, new ListOptions(), Sort.unsorted())
                                    .filter(period -> !isDeleting(period))
                                    .flatMap(period -> Flux.concat(
                                            remindExpiry(period, setting, now), remindRenewal(period, setting, now)));
                        }))
                .switchIfEmpty(Flux.empty());
    }

    private Mono<Void> remindExpiry(EntitlementPeriod period, ReminderSetting setting, OffsetDateTime now) {
        var spec = period.getSpec();
        if (spec == null || isInactive(spec.getStatus())) {
            return Mono.empty();
        }
        var endDate = spec.getEndDate();
        if (!shouldRemind(now, endDate, setting.expiryDays())) {
            return Mono.empty();
        }
        var marker = endDate.toString();
        if (marker.equals(readAnnotation(period, EXPIRY_REMINDER_ANNOTATION))) {
            return Mono.empty();
        }
        var attributes = new HashMap<String, Object>();
        attributes.put("periodName", displayName(period));
        attributes.put("endDate", formatDate(endDate));
        attributes.put("daysLeft", String.valueOf(daysLeft(now, endDate)));
        return enrichWithProvider(attributes, spec.getProviderId())
                .flatMap(enriched ->
                        emitAndMark(EXPIRY_REASON_TYPE, period, enriched, EXPIRY_REMINDER_ANNOTATION, marker));
    }

    private Mono<Void> remindRenewal(EntitlementPeriod period, ReminderSetting setting, OffsetDateTime now) {
        var spec = period.getSpec();
        if (spec == null || isInactive(spec.getStatus())) {
            return Mono.empty();
        }
        var nextBillingDate = spec.getNextBillingDate();
        if (!shouldRemind(now, nextBillingDate, setting.renewalDays())) {
            return Mono.empty();
        }
        var marker = nextBillingDate.toString();
        if (marker.equals(readAnnotation(period, RENEWAL_REMINDER_ANNOTATION))) {
            return Mono.empty();
        }
        var attributes = new HashMap<String, Object>();
        attributes.put("periodName", displayName(period));
        attributes.put("nextBillingDate", formatDate(nextBillingDate));
        attributes.put("daysLeft", String.valueOf(daysLeft(now, nextBillingDate)));
        attributes.put("amount", amountText(spec.getEstimatedNextBillingAmount()));
        attributes.put("currency", defaultString(spec.getEstimatedNextBillingCurrency()));
        return enrichWithProvider(attributes, spec.getProviderId())
                .flatMap(enriched ->
                        emitAndMark(RENEWAL_REASON_TYPE, period, enriched, RENEWAL_REMINDER_ANNOTATION, marker));
    }

    private Mono<Void> emitAndMark(
            String reasonType,
            EntitlementPeriod period,
            Map<String, Object> attributes,
            String annotation,
            String marker) {
        return notificationReasonEmitter
                .emit(
                        reasonType,
                        builder -> builder.subject(subject(period))
                                .author(UserIdentity.of(SYSTEM_AUTHOR))
                                .attributes(attributes))
                .then(Mono.defer(() -> markReminded(period, annotation, marker)))
                .doOnSuccess(ignored -> log.info(
                        "Reminder [{}] emitted for entitlement period [{}]",
                        reasonType,
                        period.getMetadata() == null
                                ? null
                                : period.getMetadata().getName()))
                .onErrorResume(error -> {
                    log.warn(
                            "Failed to emit reminder [{}] for entitlement period [{}], will retry later",
                            reasonType,
                            period.getMetadata() == null
                                    ? null
                                    : period.getMetadata().getName(),
                            error);
                    return Mono.empty();
                });
    }

    private Mono<Void> markReminded(EntitlementPeriod period, String annotation, String value) {
        var metadata = period.getMetadata();
        if (metadata == null) {
            return Mono.empty();
        }
        var annotations = metadata.getAnnotations();
        if (annotations == null) {
            annotations = new HashMap<>();
            metadata.setAnnotations(annotations);
        }
        annotations.put(annotation, value);
        return client.update(period).then().onErrorResume(error -> {
            // 标记写入失败会导致下一轮重复提醒，但不影响本次通知，记录日志等待下轮覆盖
            log.warn(
                    "Failed to record reminder marker [{}] on entitlement period [{}]",
                    annotation,
                    metadata.getName(),
                    error);
            return Mono.empty();
        });
    }

    private static Reason.Subject subject(EntitlementPeriod period) {
        return Reason.Subject.builder()
                .apiVersion(ENTITLEMENT_PERIOD_API_VERSION)
                .kind("EntitlementPeriod")
                .name(period.getMetadata() == null ? null : period.getMetadata().getName())
                .title(displayName(period))
                .build();
    }

    /**
     * 判断目标时间是否进入提醒窗口：剩余天数在 {@code 0} 到 {@code advanceDays} 之间（含边界）。
     *
     * @param now 当前时间
     * @param target 目标时间，可为空
     * @param advanceDays 提前提醒天数
     * @return 需要提醒时返回 {@code true}
     */
    static boolean shouldRemind(OffsetDateTime now, OffsetDateTime target, int advanceDays) {
        if (target == null || advanceDays < 0) {
            return false;
        }
        var days = ChronoUnit.DAYS.between(now.toLocalDate(), target.toLocalDate());
        return days >= 0 && days <= advanceDays;
    }

    static long daysLeft(OffsetDateTime now, OffsetDateTime target) {
        return Math.max(0, ChronoUnit.DAYS.between(now.toLocalDate(), target.toLocalDate()));
    }

    private static boolean isInactive(String status) {
        return STATUS_EXPIRED.equals(status) || STATUS_REVOKED.equals(status);
    }

    private static boolean isDeleting(EntitlementPeriod period) {
        return period.getMetadata() != null && period.getMetadata().getDeletionTimestamp() != null;
    }

    private static String readAnnotation(EntitlementPeriod period, String annotation) {
        var metadata = period.getMetadata();
        if (metadata == null || metadata.getAnnotations() == null) {
            return null;
        }
        return metadata.getAnnotations().get(annotation);
    }

    private static String displayName(EntitlementPeriod period) {
        var spec = period.getSpec();
        if (spec != null && StringUtils.hasText(spec.getName())) {
            return spec.getName();
        }
        return period.getMetadata() == null
                ? ""
                : defaultString(period.getMetadata().getName());
    }

    private static String formatDate(OffsetDateTime time) {
        return time.atZoneSameInstant(ZoneId.systemDefault()).format(DATE_TIME_FORMATTER);
    }

    private static String amountText(Double amount) {
        return amount == null
                ? ""
                : BigDecimal.valueOf(amount).stripTrailingZeros().toPlainString();
    }

    private static String defaultString(String value) {
        return value == null ? "" : value;
    }

    /**
     * 根据 providerId 查询供应商信息并填充到通知 attributes 中。
     *
     * <p>查询失败或 providerId 为空时，返回原始 attributes，保证通知不会因供应商数据缺失而中断。
     *
     * @param attributes 待填充的属性 Map
     * @param providerId 供应商资源名称
     * @return 填充了供应商信息的属性 Map（与输入为同一实例）
     */
    private Mono<Map<String, Object>> enrichWithProvider(Map<String, Object> attributes, String providerId) {
        if (!StringUtils.hasText(providerId)) {
            attributes.put("providerName", "");
            attributes.put("providerWebsite", "");
            return Mono.just(attributes);
        }
        return client.fetch(Provider.class, providerId)
                .map(provider -> {
                    var spec = provider.getSpec();
                    attributes.put(
                            "providerName",
                            spec != null && StringUtils.hasText(spec.getDisplayName())
                                    ? spec.getDisplayName()
                                    : defaultString(
                                            provider.getMetadata() == null
                                                    ? null
                                                    : provider.getMetadata().getName()));
                    attributes.put("providerWebsite", spec != null ? defaultString(spec.getWebsite()) : "");
                    return attributes;
                })
                .defaultIfEmpty(attributes)
                .onErrorResume(error -> {
                    log.warn(
                            "Failed to fetch provider [{}] for notification, continuing without provider info",
                            providerId,
                            error);
                    attributes.put("providerName", "");
                    attributes.put("providerWebsite", "");
                    return Mono.just(attributes);
                });
    }

    /**
     * 插件设置中的提醒配置。
     *
     * @param enabled 是否启用提醒
     * @param expiryAdvanceDays 到期前提醒天数
     * @param renewalAdvanceDays 续费前提醒天数
     * @param recipients 接收提醒的用户名列表
     */
    public record ReminderSetting(
            Boolean enabled, Integer expiryAdvanceDays, Integer renewalAdvanceDays, List<String> recipients) {

        static ReminderSetting defaults() {
            return new ReminderSetting(true, DEFAULT_EXPIRY_ADVANCE_DAYS, DEFAULT_RENEWAL_ADVANCE_DAYS, List.of());
        }

        boolean enabledOrDefault() {
            return enabled == null || enabled;
        }

        int expiryDays() {
            return normalize(expiryAdvanceDays, DEFAULT_EXPIRY_ADVANCE_DAYS);
        }

        int renewalDays() {
            return normalize(renewalAdvanceDays, DEFAULT_RENEWAL_ADVANCE_DAYS);
        }

        List<String> recipientsOrDefault() {
            return recipients == null ? List.of() : recipients;
        }

        private static int normalize(Integer value, int fallback) {
            return value == null || value < 0 ? fallback : value;
        }
    }
}
