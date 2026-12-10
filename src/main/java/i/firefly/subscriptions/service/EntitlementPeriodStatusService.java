package i.firefly.subscriptions.service;

import i.firefly.subscriptions.model.EntitlementPeriod;
import java.time.OffsetDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * 按权益有效期自动维护权益周期状态。
 *
 * <p>权益周期结束时间已过时自动置为 {@code expired}。开始时间未到的周期不在这里改写，展示层按「待生效」处理， 避免提前把资源状态写死。只有时间驱动的状态（即
 * {@code pending}、{@code active}、{@code paused}）会被改写： {@code expired} 已是过期状态无需重复写入，{@code revoked}
 * 属于人工撤销，保持不变。未填写结束时间的周期不参与自动过期。
 *
 * @author firefly
 */
@Component
@Slf4j
public class EntitlementPeriodStatusService {

    static final String STATUS_EXPIRED = "expired";

    static final String STATUS_REVOKED = "revoked";

    private final ReactiveExtensionClient client;

    public EntitlementPeriodStatusService(ReactiveExtensionClient client) {
        this.client = client;
    }

    /**
     * 扫描所有权益周期，将结束时间已过且仍处于时间驱动状态（待生效、生效中、已暂停）的周期标记为已过期。
     *
     * @return 被更新为已过期的权益周期
     */
    public Flux<EntitlementPeriod> expireOutdatedPeriods() {
        var now = OffsetDateTime.now();
        return client.listAll(EntitlementPeriod.class, new ListOptions(), Sort.unsorted())
                .filter(period -> !isDeleting(period))
                .filter(period -> shouldExpire(period, now))
                .concatMap(period -> {
                    period.getSpec().setStatus(STATUS_EXPIRED);
                    log.info(
                            "Entitlement period [{}] expired automatically, start: {}, end: {}",
                            period.getMetadata() == null
                                    ? null
                                    : period.getMetadata().getName(),
                            period.getSpec().getStartDate(),
                            period.getSpec().getEndDate());
                    return client.update(period)
                            // 单条更新失败（例如并发编辑冲突）不应中断本轮巡检，交给下一轮重试
                            .onErrorResume(error -> {
                                log.warn(
                                        "Failed to expire entitlement period [{}], will retry later",
                                        period.getMetadata() == null
                                                ? null
                                                : period.getMetadata().getName(),
                                        error);
                                return Mono.empty();
                            });
                });
    }

    private static boolean isDeleting(EntitlementPeriod period) {
        return period.getMetadata() != null && period.getMetadata().getDeletionTimestamp() != null;
    }

    /**
     * 判断权益周期是否已过结束时间而应自动过期。
     *
     * @param period 权益周期
     * @param now 当前时间
     * @return 需要置为已过期时返回 {@code true}
     */
    static boolean shouldExpire(EntitlementPeriod period, OffsetDateTime now) {
        var spec = period.getSpec();
        if (spec == null || !StringUtils.hasText(spec.getStatus())) {
            return false;
        }
        var status = spec.getStatus();
        if (STATUS_EXPIRED.equals(status) || STATUS_REVOKED.equals(status)) {
            return false;
        }
        return isAfterEnd(spec.getEndDate(), now);
    }

    private static boolean isAfterEnd(OffsetDateTime endDate, OffsetDateTime now) {
        return endDate != null && now.isAfter(endDate);
    }
}
