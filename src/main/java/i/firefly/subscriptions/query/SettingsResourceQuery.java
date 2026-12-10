package i.firefly.subscriptions.query;

import static i.firefly.subscriptions.query.PageParams.normalizePage;
import static i.firefly.subscriptions.query.PageParams.normalizeSize;
import static run.halo.app.extension.index.query.Queries.and;
import static run.halo.app.extension.index.query.Queries.contains;
import static run.halo.app.extension.index.query.Queries.isNull;
import static run.halo.app.extension.index.query.Queries.or;

import i.firefly.subscriptions.model.BenefitType;
import i.firefly.subscriptions.model.Category;
import i.firefly.subscriptions.model.Model;
import i.firefly.subscriptions.model.PaymentMethod;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.Tag;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Sort;
import org.springframework.util.MultiValueMap;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;
import run.halo.app.extension.Extension;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.PageRequest;
import run.halo.app.extension.PageRequestImpl;
import run.halo.app.extension.index.query.Condition;
import run.halo.app.extension.router.SortableRequest;
import run.halo.app.extension.router.selector.FieldSelector;

/**
 * 设置页配置资源列表查询参数。
 *
 * <p>不同资源类型的关键字匹配字段不同，统一转换为索引查询条件。
 *
 * @author firefly
 */
public class SettingsResourceQuery extends SortableRequest {

    private final MultiValueMap<String, String> queryParams;

    public SettingsResourceQuery(ServerWebExchange exchange) {
        super(exchange);
        this.queryParams = exchange.getRequest().getQueryParams();
    }

    /**
     * 设置资源类型：Category、Model、BenefitType、PaymentMethod、Tag 或 Plan。
     *
     * @return 资源类型，空时为 {@code null}
     */
    public String getKind() {
        return StringUtils.defaultIfBlank(queryParams.getFirst("kind"), null);
    }

    /**
     * 关键字，按资源类型的可搜索字段匹配。
     *
     * @return 去除空白后的关键字，空时为 {@code null}
     */
    public String getKeyword() {
        return StringUtils.defaultIfBlank(queryParams.getFirst("keyword"), null);
    }

    /**
     * 解析资源类型对应的扩展模型。
     *
     * @param kind 资源类型
     * @return 扩展模型类型
     */
    public static Class<? extends Extension> resolveType(String kind) {
        return switch (kind == null ? "" : kind) {
            case "Category" -> Category.class;
            case "Model" -> Model.class;
            case "BenefitType" -> BenefitType.class;
            case "PaymentMethod" -> PaymentMethod.class;
            case "Tag" -> Tag.class;
            case "Plan" -> Plan.class;
            default -> throw new ServerWebInputException("Unsupported settings kind: " + kind);
        };
    }

    @Override
    public ListOptions toListOptions() {
        Condition query = isNull("metadata.deletionTimestamp");
        if (StringUtils.isNotBlank(getKeyword())) {
            var keyword = getKeyword();
            Condition keywordQuery =
                    switch (getKind() == null ? "" : getKind()) {
                        case "Category", "Model" ->
                            or(
                                    contains("spec.id", keyword),
                                    contains("spec.displayName", keyword),
                                    contains("spec.description", keyword));
                        case "BenefitType" ->
                            or(
                                    contains("spec.id", keyword),
                                    contains("spec.displayName", keyword),
                                    contains("spec.description", keyword));
                        case "PaymentMethod" ->
                            or(
                                    contains("spec.id", keyword),
                                    contains("spec.name", keyword),
                                    contains("spec.description", keyword));
                        case "Tag" -> or(contains("spec.id", keyword), contains("spec.name", keyword));
                        case "Plan" ->
                            or(
                                    contains("spec.name", keyword),
                                    contains("spec.description", keyword),
                                    contains("metadata.name", keyword));
                        default -> throw new ServerWebInputException("Unsupported settings kind: " + getKind());
                    };
            query = and(query, keywordQuery);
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
