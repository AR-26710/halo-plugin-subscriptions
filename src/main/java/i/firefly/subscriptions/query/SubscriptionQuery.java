package i.firefly.subscriptions.query;

import static i.firefly.subscriptions.query.PageParams.normalizePage;
import static i.firefly.subscriptions.query.PageParams.normalizeSize;
import static run.halo.app.extension.index.query.Queries.and;
import static run.halo.app.extension.index.query.Queries.contains;
import static run.halo.app.extension.index.query.Queries.equal;
import static run.halo.app.extension.index.query.Queries.in;
import static run.halo.app.extension.index.query.Queries.isNull;
import static run.halo.app.extension.index.query.Queries.or;

import java.util.ArrayList;
import java.util.Collection;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Sort;
import org.springframework.util.MultiValueMap;
import org.springframework.web.server.ServerWebExchange;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.PageRequest;
import run.halo.app.extension.PageRequestImpl;
import run.halo.app.extension.index.query.Condition;
import run.halo.app.extension.router.SortableRequest;
import run.halo.app.extension.router.selector.FieldSelector;

/**
 * 订阅列表查询参数。
 *
 * <p>分页、排序与过滤条件统一转换为 Halo 的 {@link ListOptions} 与 {@link PageRequest}， 由索引层完成分页，避免把全部数据加载到内存后再切片。
 *
 * @author firefly
 */
public class SubscriptionQuery extends SortableRequest {

    /** 默认展示顺序：优先级升序，未设置时排最后；同优先级按创建时间倒序，最后按名称升序。 */
    private static final Sort DEFAULT_SORT = Sort.by(
            Sort.Order.asc("spec.priority"),
            Sort.Order.desc("metadata.creationTimestamp"),
            Sort.Order.asc("metadata.name"));

    private final MultiValueMap<String, String> queryParams;

    public SubscriptionQuery(ServerWebExchange exchange) {
        super(exchange);
        this.queryParams = exchange.getRequest().getQueryParams();
    }

    /**
     * 关键字，匹配套餐名称、供应商旧文本，以及名称命中关键字的账户与供应商。
     *
     * @return 去除空白后的关键字，空时为 {@code null}
     */
    public String getKeyword() {
        return StringUtils.defaultIfBlank(queryParams.getFirst("keyword"), null);
    }

    /**
     * 账户资源名称。
     *
     * @return 账户资源名称，空时为 {@code null}
     */
    public String getAccountId() {
        return StringUtils.defaultIfBlank(queryParams.getFirst("accountId"), null);
    }

    /**
     * 供应商资源名称，同时兼容历史 {@code spec.provider} 文本。
     *
     * @return 供应商资源名称，空时为 {@code null}
     */
    public String getProviderId() {
        return StringUtils.defaultIfBlank(queryParams.getFirst("providerId"), null);
    }

    /**
     * 构建订阅列表的索引查询条件。
     *
     * @param matchedAccountIds 名称命中关键字的账户资源名称
     * @param matchedProviderIds 显示名称命中关键字的供应商资源名称
     * @param matchedPlanIds 名称命中关键字的套餐资源名称
     * @return 列表查询条件
     */
    public ListOptions toListOptions(
            Collection<String> matchedAccountIds,
            Collection<String> matchedProviderIds,
            Collection<String> matchedPlanIds) {
        Condition query = isNull("metadata.deletionTimestamp");
        if (StringUtils.isNotBlank(getAccountId())) {
            query = and(query, equal("spec.accountId", getAccountId()));
        }
        if (StringUtils.isNotBlank(getProviderId())) {
            query = and(query, or(equal("spec.providerId", getProviderId()), equal("spec.provider", getProviderId())));
        }
        if (StringUtils.isNotBlank(getKeyword())) {
            Condition keywordQuery =
                    or(contains("spec.provider", getKeyword()), contains("metadata.name", getKeyword()));
            if (matchedAccountIds != null && !matchedAccountIds.isEmpty()) {
                keywordQuery = or(keywordQuery, in("spec.accountId", new ArrayList<Object>(matchedAccountIds)));
            }
            if (matchedProviderIds != null && !matchedProviderIds.isEmpty()) {
                keywordQuery = or(keywordQuery, in("spec.providerId", new ArrayList<Object>(matchedProviderIds)));
            }
            if (matchedPlanIds != null && !matchedPlanIds.isEmpty()) {
                keywordQuery = or(keywordQuery, in("spec.planId", new ArrayList<Object>(matchedPlanIds)));
            }
            query = and(query, keywordQuery);
        }
        var options = new ListOptions();
        options.setFieldSelector(FieldSelector.of(query));
        return options;
    }

    @Override
    public PageRequest toPageRequest() {
        // SortableRequest#getSort 始终会追加默认排序，无法用 isUnsorted 判断是否显式指定排序，
        // 因此直接检查查询参数，未指定时才使用订阅优先级顺序。
        var sort = hasExplicitSort() ? getSort() : DEFAULT_SORT;
        return PageRequestImpl.of(normalizePage(getPage()), normalizeSize(getSize()), sort);
    }

    private boolean hasExplicitSort() {
        var values = queryParams.get("sort");
        return values != null && values.stream().anyMatch(StringUtils::isNotBlank);
    }
}
