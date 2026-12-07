package i.firefly.subscriptions.query;

import static i.firefly.subscriptions.query.PageParams.normalizePage;
import static i.firefly.subscriptions.query.PageParams.normalizeSize;
import static run.halo.app.extension.index.query.Queries.and;
import static run.halo.app.extension.index.query.Queries.equal;
import static run.halo.app.extension.index.query.Queries.isNull;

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
 * 套餐模板列表查询参数。
 *
 * @author firefly
 */
public class PlanQuery extends SortableRequest {

    private final MultiValueMap<String, String> queryParams;

    public PlanQuery(ServerWebExchange exchange) {
        super(exchange);
        this.queryParams = exchange.getRequest().getQueryParams();
    }

    /**
     * 供应商资源名称。
     *
     * @return 供应商资源名称，空时为 {@code null}
     */
    public String getProviderId() {
        return StringUtils.defaultIfBlank(queryParams.getFirst("providerId"), null);
    }

    @Override
    public ListOptions toListOptions() {
        Condition query = isNull("metadata.deletionTimestamp");
        if (StringUtils.isNotBlank(getProviderId())) {
            query = and(query, equal("spec.providerId", getProviderId()));
        }
        var options = new ListOptions();
        options.setFieldSelector(FieldSelector.of(query));
        return options;
    }

    @Override
    public PageRequest toPageRequest() {
        var sort = getSort();
        if (sort.isUnsorted()) {
            sort = Sort.by(Sort.Order.desc("metadata.creationTimestamp"), Sort.Order.asc("metadata.name"));
        }
        return PageRequestImpl.of(normalizePage(getPage()), normalizeSize(getSize()), sort);
    }
}
