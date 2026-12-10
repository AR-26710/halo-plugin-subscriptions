package i.firefly.subscriptions.service;

import static i.firefly.subscriptions.endpoint.ConsoleDtos.AppendStart;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.CascadeDeleteResult;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.SyncChildrenRequest;
import static i.firefly.subscriptions.endpoint.ConsoleDtos.SyncChildrenResult;

import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.Transaction;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.Extension;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * 权益周期的业务动作服务。
 *
 * <p>负责顺延起点计算、随附周期同步与级联删除等写操作。
 *
 * @author firefly
 */
@Component
public class EntitlementPeriodActionService {

    private static final Set<String> PERIOD_STATUSES = Set.of("pending", "active", "expired", "revoked", "paused");

    private final ReactiveExtensionClient client;

    public EntitlementPeriodActionService(ReactiveExtensionClient client) {
        this.client = client;
    }

    /**
     * 计算追加权益周期时应从哪个时间点开始。
     *
     * @param subscriptionId 订阅资源名称，优先使用
     * @param planId 套餐资源名称
     * @param accountId 账户资源名称
     * @param providerId 供应商资源名称
     * @return 最晚结束时间，未找到时为 {@code null}
     */
    public Mono<AppendStart> getAppendStart(String subscriptionId, String planId, String accountId, String providerId) {
        Flux<EntitlementPeriod> source;
        if (StringUtils.hasText(subscriptionId)) {
            source = periodsBySubscription(subscriptionId);
        } else if (StringUtils.hasText(planId)) {
            source = listActive(EntitlementPeriod.class)
                    .filter(period -> period.getSpec() != null)
                    .filter(period -> planId.equals(period.getSpec().getPlanId()))
                    .filter(period -> matchesPeriodScope(period, accountId, providerId));
        } else {
            return Mono.just(new AppendStart(null));
        }
        return source.filter(period -> period.getSpec() != null)
                .map(period -> period.getSpec().getEndDate())
                .filter(date -> date != null)
                .collectList()
                .map(dates -> new AppendStart(dates.stream()
                        .max(OffsetDateTime::compareTo)
                        .map(OffsetDateTime::toString)
                        .orElse(null)));
    }

    /**
     * 同步主周期的随附会员周期时间与状态。
     *
     * @param parentName 主周期资源名称
     * @param request 需要同步的字段
     * @return 同步结果
     */
    public Mono<SyncChildrenResult> syncChildren(String parentName, SyncChildrenRequest request) {
        if (request == null) {
            return Mono.error(new ServerWebInputException("Request body is required"));
        }
        var startDate = parseDate(request.startDate(), "startDate");
        var endDate = parseDate(request.endDate(), "endDate");
        if (StringUtils.hasText(request.status()) && !PERIOD_STATUSES.contains(request.status())) {
            return Mono.error(new ServerWebInputException("Invalid status: " + request.status()));
        }
        return client.fetch(EntitlementPeriod.class, parentName)
                .switchIfEmpty(Mono.error(new ServerWebInputException("Entitlement period not found")))
                .flatMapMany(parent -> periodsByParent(parentName))
                .concatMap(child -> {
                    var spec = child.getSpec();
                    if (startDate != null) {
                        spec.setStartDate(startDate);
                    }
                    if (endDate != null) {
                        spec.setEndDate(endDate);
                    }
                    if (StringUtils.hasText(request.status())) {
                        spec.setStatus(request.status());
                    }
                    if (StringUtils.hasText(request.source())) {
                        spec.setSource(request.source());
                    }
                    return client.update(child);
                })
                .count()
                .map(count -> new SyncChildrenResult(count.intValue()));
    }

    /**
     * 级联删除权益周期及其关联交易，并清理没有剩余周期的自动订阅。
     *
     * @param name 权益周期资源名称
     * @return 删除结果
     */
    public Mono<CascadeDeleteResult> deletePeriodCascade(String name) {
        return client.fetch(EntitlementPeriod.class, name)
                .switchIfEmpty(Mono.error(new ServerWebInputException("Entitlement period not found")))
                .flatMap(period -> {
                    var childrenMono = StringUtils.hasText(period.getSpec().getParentPeriodId())
                            ? Mono.just(List.<EntitlementPeriod>of())
                            : periodsByParent(name).collectList();
                    return childrenMono.flatMap(children -> {
                        var targets = new ArrayList<EntitlementPeriod>(children);
                        targets.add(period);
                        var mainSubscriptionId = period.getSpec().getSubscriptionId();
                        var autoSubscriptionIds = children.stream()
                                .map(child -> child.getSpec().getSubscriptionId())
                                .filter(StringUtils::hasText)
                                .filter(subscriptionId -> !subscriptionId.equals(mainSubscriptionId))
                                .distinct()
                                .toList();
                        return Flux.fromIterable(targets)
                                .concatMap(target -> deleteTransactionsByPeriod(
                                                target.getMetadata().getName())
                                        .flatMap(
                                                deleted -> client.delete(target).thenReturn(deleted)))
                                .collectList()
                                .map(counts -> counts.stream()
                                        .mapToLong(Long::longValue)
                                        .sum())
                                .flatMap(deletedTransactions -> cleanupAutoSubscriptions(autoSubscriptionIds)
                                        .map(deletedSubscriptions -> new CascadeDeleteResult(
                                                targets.size(), deletedTransactions.intValue(), deletedSubscriptions)));
                    });
                });
    }

    private Flux<EntitlementPeriod> periodsBySubscription(String subscriptionId) {
        return listActive(EntitlementPeriod.class)
                .filter(period -> period.getSpec() != null)
                .filter(period -> subscriptionId.equals(period.getSpec().getSubscriptionId()));
    }

    private Flux<EntitlementPeriod> periodsByParent(String parentPeriodId) {
        return listActive(EntitlementPeriod.class)
                .filter(period -> period.getSpec() != null)
                .filter(period -> parentPeriodId.equals(period.getSpec().getParentPeriodId()));
    }

    private Flux<Transaction> transactionsByPeriod(String periodName) {
        return listActive(Transaction.class)
                .filter(transaction -> transaction.getSpec() != null)
                .filter(transaction -> periodName.equals(transaction.getSpec().getEntitlementPeriodId()));
    }

    private Mono<Long> deleteTransactionsByPeriod(String periodName) {
        return transactionsByPeriod(periodName)
                .collectList()
                .flatMap(transactions -> Flux.fromIterable(transactions)
                        .concatMap(client::delete)
                        .count());
    }

    private Mono<Integer> cleanupAutoSubscriptions(List<String> subscriptionIds) {
        return Flux.fromIterable(subscriptionIds)
                .concatMap(subscriptionId -> client.fetch(Subscription.class, subscriptionId)
                        .filter(subscription -> subscription.getSpec() != null)
                        .filter(subscription ->
                                Boolean.TRUE.equals(subscription.getSpec().getAutoCreated()))
                        .flatMap(subscription -> periodsBySubscription(subscriptionId)
                                .hasElements()
                                .flatMap(hasRemaining -> hasRemaining ? Mono.empty() : client.delete(subscription)))
                        .thenReturn(1))
                .count()
                .map(Long::intValue);
    }

    private static boolean matchesPeriodScope(EntitlementPeriod period, String accountId, String providerId) {
        var spec = period.getSpec();
        if (StringUtils.hasText(accountId)
                && StringUtils.hasText(spec.getAccountId())
                && !accountId.equals(spec.getAccountId())) {
            return false;
        }
        return !StringUtils.hasText(providerId)
                || !StringUtils.hasText(spec.getProviderId())
                || providerId.equals(spec.getProviderId());
    }

    private static OffsetDateTime parseDate(String value, String field) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value);
        } catch (DateTimeParseException e) {
            throw new ServerWebInputException("Invalid " + field + ": " + value);
        }
    }

    private boolean isActive(Extension item) {
        return item.getMetadata() == null || item.getMetadata().getDeletionTimestamp() == null;
    }

    private <T extends Extension> Flux<T> listActive(Class<T> type) {
        return client.listAll(type, new ListOptions(), Sort.unsorted()).filter(this::isActive);
    }
}
