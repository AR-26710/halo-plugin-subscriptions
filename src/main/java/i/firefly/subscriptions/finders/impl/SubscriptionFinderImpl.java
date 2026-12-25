package i.firefly.subscriptions.finders.impl;

import static org.springframework.util.StringUtils.hasText;
import static run.halo.app.extension.index.query.Queries.equal;
import static run.halo.app.extension.index.query.Queries.isNull;

import i.firefly.subscriptions.SubscriptionReferences;
import i.firefly.subscriptions.finders.SubscriptionFinder;
import i.firefly.subscriptions.model.Account;
import i.firefly.subscriptions.model.BenefitType;
import i.firefly.subscriptions.model.Category;
import i.firefly.subscriptions.model.EntitlementPeriod;
import i.firefly.subscriptions.model.Model;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.Tag;
import i.firefly.subscriptions.model.Transaction;
import i.firefly.subscriptions.query.PageParams;
import i.firefly.subscriptions.vo.SubscriptionVo;
import i.firefly.subscriptions.vo.TransactionVo;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Sort;
import org.springframework.web.filter.reactive.ServerWebExchangeContextFilter;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.context.ContextView;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ListResult;
import run.halo.app.extension.ReactivePresentationExtensionClient;
import run.halo.app.theme.finders.Finder;

/**
 * {@link SubscriptionFinder} 的默认实现。
 *
 * <p>Finder 名称带有插件前缀，主题中以 {@code pluginSubscriptionsFinder} 访问。返回的视图会在一次查询中解析供应商、账户、 套餐、分类和当前权益周期，只暴露可公开的展示数据。
 *
 * @author firefly
 */
@Finder("pluginSubscriptionsFinder")
public class SubscriptionFinderImpl implements SubscriptionFinder {

    private static final ListOptions ACTIVE_RESOURCES =
            ListOptions.builder().andQuery(isNull("metadata.deletionTimestamp")).build();

    private static final Sort TRANSACTION_TIME_DESC = Sort.by(
            Sort.Order.desc("spec.transactionTime"),
            Sort.Order.desc("metadata.creationTimestamp"),
            Sort.Order.asc("metadata.name"));

    private static final Set<String> SETTLED_STATUSES = Set.of("completed", "refunded", "partially_refunded");

    /** 公开读取边界：在本地化上下文中返回当前语言的展示投影。 */
    private final ReactivePresentationExtensionClient reactiveExtensionClient;

    public SubscriptionFinderImpl(ReactivePresentationExtensionClient reactiveExtensionClient) {
        this.reactiveExtensionClient = reactiveExtensionClient;
    }

    @Override
    public Flux<SubscriptionVo> listAll() {
        return Flux.deferContextual(contextView -> {
            var locale = resolveLocale(contextView);
            return loadReferences()
                    .flatMapMany(references -> reactiveExtensionClient
                            .listAll(Subscription.class, ACTIVE_RESOURCES, Sort.unsorted())
                            .sort(Subscription.displayOrder())
                            .map(subscription -> SubscriptionVo.from(subscription, references, locale))
                            .filter(SubscriptionFinderImpl::hasEntitlementPeriod));
        });
    }

    @Override
    public Mono<ListResult<SubscriptionVo>> list(Integer page, Integer size) {
        var normalizedPage = PageParams.normalizePage(page);
        var normalizedSize = PageParams.normalizeSize(size);
        return listAll().collectList().map(subscriptions -> {
            var fromIndex = (int) Math.min((long) (normalizedPage - 1) * normalizedSize, subscriptions.size());
            var toIndex = Math.min(fromIndex + normalizedSize, subscriptions.size());
            return new ListResult<>(
                    normalizedPage, normalizedSize, subscriptions.size(), subscriptions.subList(fromIndex, toIndex));
        });
    }

    @Override
    public Mono<SubscriptionVo> get(String name) {
        return Mono.deferContextual(contextView -> {
            var locale = resolveLocale(contextView);
            return loadReferences()
                    .flatMap(references -> reactiveExtensionClient
                            .fetch(Subscription.class, name)
                            .filter(SubscriptionFinderImpl::isActive)
                            .map(subscription -> SubscriptionVo.from(subscription, references, locale))
                            .filter(SubscriptionFinderImpl::hasEntitlementPeriod));
        });
    }

    @Override
    public Flux<TransactionVo> listTransactions(String subscriptionId) {
        if (!hasText(subscriptionId)) {
            return Flux.empty();
        }
        var options = ListOptions.builder()
                .andQuery(equal("spec.subscriptionId", subscriptionId))
                .andQuery(isNull("metadata.deletionTimestamp"))
                .build();
        return Flux.deferContextual(contextView -> {
            var locale = resolveLocale(contextView);
            return reactiveExtensionClient
                    .listAll(Transaction.class, options, TRANSACTION_TIME_DESC)
                    .filter(transaction -> transaction.getSpec() != null
                            && SETTLED_STATUSES.contains(transaction.getSpec().getStatus()))
                    .map(transaction -> TransactionVo.from(transaction, locale))
                    .filter(Objects::nonNull);
        });
    }

    @Override
    public Mono<Long> count() {
        return listAll().count();
    }

    private static boolean hasEntitlementPeriod(SubscriptionVo subscription) {
        return subscription.getEntitlement() != null;
    }

    /**
     * 解析当前主题请求的语言；没有请求上下文时返回 {@code null}，由视图回退到源语言。
     *
     * <p>语言解析规则与 Halo 主题模板的 {@code #locale} 一致：{@code language} 查询参数、语言 Cookie、 用户语言偏好，最后是 {@code Accept-Language} 请求头。
     *
     * @param contextView 当前订阅的 Reactor 上下文
     * @return 目标语言，无法解析时为 {@code null}
     */
    private static Locale resolveLocale(ContextView contextView) {
        return ServerWebExchangeContextFilter.getExchange(contextView)
                .map(exchange -> exchange.getLocaleContext().getLocale())
                .orElse(null);
    }

    private Mono<SubscriptionReferences> loadReferences() {
        return Mono.zip(
                        activeList(Provider.class)
                                .filter(provider ->
                                        hasText(provider.getMetadata().getName()))
                                .collectMap(provider -> provider.getMetadata().getName(), provider -> provider),
                        activeList(Account.class)
                                .filter(account -> hasText(account.getMetadata().getName()))
                                .collectMap(account -> account.getMetadata().getName(), account -> account),
                        activeList(Plan.class)
                                .filter(plan -> hasText(plan.getMetadata().getName()))
                                .collectMap(plan -> plan.getMetadata().getName(), plan -> plan),
                        activeList(Category.class)
                                .filter(category -> category.getSpec() != null
                                        && hasText(category.getSpec().getId()))
                                .collectMap(
                                        category -> category.getSpec().getId(),
                                        category -> category.getSpec().getDisplayName()),
                        activeList(Model.class)
                                .filter(model -> model.getSpec() != null
                                        && hasText(model.getSpec().getId()))
                                .collectMap(
                                        model -> model.getSpec().getId(),
                                        model -> model.getSpec().getDisplayName()),
                        activeList(BenefitType.class)
                                .filter(benefitType -> benefitType.getSpec() != null
                                        && hasText(benefitType.getSpec().getId()))
                                .collectMap(
                                        benefitType -> benefitType.getSpec().getId(),
                                        benefitType -> benefitType.getSpec().getDisplayName()),
                        activeList(Tag.class)
                                .filter(tag -> tag.getSpec() != null
                                        && hasText(tag.getSpec().getId()))
                                .collectMap(
                                        tag -> tag.getSpec().getId(),
                                        tag -> tag.getSpec().getName()),
                        activeList(EntitlementPeriod.class)
                                .filter(period -> period.getSpec() != null
                                        && hasText(period.getSpec().getSubscriptionId()))
                                .collectMultimap(period -> period.getSpec().getSubscriptionId(), period -> period))
                .flatMap(tuple -> loadPeriodTransactions()
                        .map(transactions -> new SubscriptionReferences(
                                tuple.getT1(),
                                tuple.getT2(),
                                tuple.getT3(),
                                tuple.getT4(),
                                tuple.getT5(),
                                tuple.getT6(),
                                tuple.getT7(),
                                toLists(tuple.getT8()),
                                transactions)));
    }

    private Mono<Map<String, List<Transaction>>> loadPeriodTransactions() {
        return activeList(Transaction.class)
                .filter(transaction -> transaction.getSpec() != null
                        && hasText(transaction.getSpec().getEntitlementPeriodId()))
                .filter(transaction ->
                        SETTLED_STATUSES.contains(transaction.getSpec().getStatus()))
                .collectMultimap(
                        transaction -> transaction.getSpec().getEntitlementPeriodId(), transaction -> transaction)
                .map(SubscriptionFinderImpl::toLists);
    }

    private <T extends AbstractExtension> Flux<T> activeList(Class<T> type) {
        return reactiveExtensionClient.listAll(type, ACTIVE_RESOURCES, Sort.unsorted());
    }

    private static <T> Map<String, List<T>> toLists(Map<String, Collection<T>> items) {
        var result = new HashMap<String, List<T>>();
        items.forEach((key, values) -> result.put(key, List.copyOf(values)));
        return Map.copyOf(result);
    }

    private static boolean isActive(Subscription subscription) {
        return subscription.getMetadata() == null || subscription.getMetadata().getDeletionTimestamp() == null;
    }
}
