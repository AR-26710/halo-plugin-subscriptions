package i.firefly.subscriptions.search;

import static run.halo.app.extension.index.query.Queries.isNull;

import i.firefly.subscriptions.model.BenefitType;
import i.firefly.subscriptions.model.BenefitTypeSpec;
import i.firefly.subscriptions.model.Category;
import i.firefly.subscriptions.model.CategorySpec;
import i.firefly.subscriptions.model.Model;
import i.firefly.subscriptions.model.ModelSpec;
import i.firefly.subscriptions.model.Plan;
import i.firefly.subscriptions.model.PlanSpec;
import i.firefly.subscriptions.model.Provider;
import i.firefly.subscriptions.model.ProviderSpec;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.model.Tag;
import i.firefly.subscriptions.model.TagSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.ExtensionUtil;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.extension.Ref;
import run.halo.app.search.HaloDocument;
import run.halo.app.search.HaloDocumentsProvider;

/**
 * 为 Halo 搜索引擎提供可索引的订阅文档。
 *
 * <p>每条 {@link Subscription} 会被转换为一条 {@link HaloDocument}， 标题取套餐名称（回退到供应商名称），内容包含供应商、套餐描述、分类、商业模式、
 * 权益类型和标签等公开信息，permalink 指向主题端订阅详情页 {@code /subscriptions/{name}}。
 *
 * @author firefly
 */
@Component
@RequiredArgsConstructor
public class SubscriptionHaloDocumentsProvider implements HaloDocumentsProvider {

    /** 文档类型标识，与 Halo 内置的 {@code post.content.halo.run} 格式保持一致。 */
    public static final String DOCUMENT_TYPE = "subscription.plugin.firefly.i.content.halo.run";

    /** 主题端订阅详情页路径前缀。 */
    private static final String PERMALINK_PREFIX = "/subscriptions/";

    private static final ListOptions ACTIVE_RESOURCES =
            ListOptions.builder().andQuery(isNull("metadata.deletionTimestamp")).build();

    private final ReactiveExtensionClient reactiveExtensionClient;

    @Override
    public Flux<HaloDocument> fetchAll() {
        return loadReferenceMaps()
                .flatMapMany(maps -> reactiveExtensionClient
                        .listAll(Subscription.class, ACTIVE_RESOURCES, Sort.unsorted())
                        .map(subscription -> convert(subscription, maps)));
    }

    @Override
    public Mono<HaloDocument> fetchByRef(Ref ref) {
        if (ref == null || !Ref.groupKindEquals(ref, Subscription.GVK)) {
            return Mono.empty();
        }
        var name = ref.getName();
        if (!StringUtils.hasText(name)) {
            return Mono.empty();
        }
        return reactiveExtensionClient
                .fetch(Subscription.class, name)
                .filter(subscription -> !ExtensionUtil.isDeleted(subscription))
                .flatMap(subscription -> loadReferenceMaps().map(maps -> convert(subscription, maps)));
    }

    @Override
    public String getType() {
        return DOCUMENT_TYPE;
    }

    private Mono<ReferenceMaps> loadReferenceMaps() {
        return Mono.zip(
                        extensionsByName(Provider.class),
                        extensionsByName(Plan.class),
                        displayNamesBy(
                                Category.class, Category::getSpec, CategorySpec::getId, CategorySpec::getDisplayName),
                        displayNamesBy(Model.class, Model::getSpec, ModelSpec::getId, ModelSpec::getDisplayName),
                        displayNamesBy(
                                BenefitType.class,
                                BenefitType::getSpec,
                                BenefitTypeSpec::getId,
                                BenefitTypeSpec::getDisplayName),
                        displayNamesBy(Tag.class, Tag::getSpec, TagSpec::getId, TagSpec::getName))
                .map(tuple -> new ReferenceMaps(
                        tuple.getT1(), tuple.getT2(), tuple.getT3(), tuple.getT4(), tuple.getT5(), tuple.getT6()));
    }

    private HaloDocument convert(Subscription subscription, ReferenceMaps maps) {
        return convert(
                subscription,
                maps.providers(),
                maps.plans(),
                maps.categoryNames(),
                maps.modelNames(),
                maps.benefitTypeNames(),
                maps.tagNames());
    }

    private record ReferenceMaps(
            Map<String, Provider> providers,
            Map<String, Plan> plans,
            Map<String, String> categoryNames,
            Map<String, String> modelNames,
            Map<String, String> benefitTypeNames,
            Map<String, String> tagNames) {}

    /** 将订阅资源转换为搜索文档。 */
    HaloDocument convert(
            Subscription subscription,
            Map<String, Provider> providers,
            Map<String, Plan> plans,
            Map<String, String> categoryNames,
            Map<String, String> modelNames,
            Map<String, String> benefitTypeNames,
            Map<String, String> tagNames) {
        var metadata = subscription.getMetadata();
        var spec = subscription.getSpec();
        var haloDoc = new HaloDocument();
        var metadataName = metadata == null ? null : metadata.getName();

        haloDoc.setMetadataName(metadataName);
        haloDoc.setResourceRef(Ref.of(subscription));
        haloDoc.setType(DOCUMENT_TYPE);
        haloDoc.setId(DOCUMENT_TYPE + (metadataName == null ? "" : "-" + metadataName));

        var provider = lookup(providers, spec == null ? null : spec.getProviderId());
        var plan = lookup(plans, spec == null ? null : spec.getPlanId());
        ProviderSpec providerSpec = provider == null ? null : provider.getSpec();
        PlanSpec planSpec = plan == null ? null : plan.getSpec();

        // 标题优先取套餐名称，其次供应商显示名，最后回退到 metadata name
        haloDoc.setTitle(firstNonBlank(
                planSpec == null ? null : planSpec.getName(),
                providerSpec == null ? null : providerSpec.getDisplayName(),
                spec == null ? null : spec.getProvider(),
                metadataName));

        haloDoc.setDescription(firstNonBlank(
                planSpec == null ? null : planSpec.getDescription(),
                providerSpec == null ? null : providerSpec.getDescription()));

        haloDoc.setPublished(true);
        haloDoc.setRecycled(false);
        haloDoc.setExposed(true);
        haloDoc.setPermalink(StringUtils.hasText(metadataName) ? PERMALINK_PREFIX + metadataName : null);

        haloDoc.setContent(buildContent(providerSpec, planSpec, categoryNames, modelNames, benefitTypeNames, tagNames));

        // categories: PlanSpec 只有单个 categoryId，包装为单元素列表
        haloDoc.setCategories(
                planSpec == null || !StringUtils.hasText(planSpec.getCategoryId())
                        ? List.of()
                        : List.of(resolveName(categoryNames, planSpec.getCategoryId())));

        // tags: PlanSpec.getTags() 返回 List<String>（业务 ID），需要翻译为展示名
        haloDoc.setTags(resolveNameList(planSpec == null ? null : planSpec.getTags(), tagNames));

        haloDoc.setCreationTimestamp(metadata == null ? null : metadata.getCreationTimestamp());
        haloDoc.setUpdateTimestamp(metadata == null ? null : metadata.getCreationTimestamp());

        return haloDoc;
    }

    // --- 辅助方法 ---

    private String buildContent(
            ProviderSpec providerSpec,
            PlanSpec planSpec,
            Map<String, String> categoryNames,
            Map<String, String> modelNames,
            Map<String, String> benefitTypeNames,
            Map<String, String> tagNames) {
        var parts = new ArrayList<String>();
        if (providerSpec != null) {
            addIfPresent(parts, providerSpec.getDisplayName());
            addIfPresent(parts, providerSpec.getDescription());
            addIfPresent(parts, providerSpec.getWebsite());
        }
        if (planSpec != null) {
            addIfPresent(parts, planSpec.getName());
            addIfPresent(parts, planSpec.getDescription());
            addIfPresent(parts, resolveName(categoryNames, planSpec.getCategoryId()));
            addIfPresent(parts, resolveName(modelNames, planSpec.getModelId()));
            addIfPresent(parts, joinNames(planSpec.getBenefitTypes(), benefitTypeNames));
            addIfPresent(parts, joinNames(planSpec.getTags(), tagNames));
            addIfPresent(parts, planSpec.getCurrency());
            addIfPresent(parts, planSpec.getRenewalType());
        }
        return parts.stream().filter(StringUtils::hasText).distinct().collect(Collectors.joining(" "));
    }

    private static void addIfPresent(List<String> parts, String value) {
        if (StringUtils.hasText(value)) {
            parts.add(value);
        }
    }

    /** 加载活跃资源，键为 metadata.name，值为完整资源对象。 */
    private <T extends AbstractExtension> Mono<Map<String, T>> extensionsByName(Class<T> type) {
        return reactiveExtensionClient
                .listAll(type, ACTIVE_RESOURCES, Sort.unsorted())
                .filter(item -> StringUtils.hasText(item.getMetadata().getName()))
                .collectMap(item -> item.getMetadata().getName(), item -> item);
    }

    /**
     * 加载活跃资源的业务 ID 到展示名称映射。
     *
     * @param type 资源类型
     * @param specExtractor 从资源获取 spec 的函数
     * @param idExtractor 从 spec 获取业务 ID 的函数
     * @param nameExtractor 从 spec 获取展示名称的函数
     * @return Map<业务ID, 展示名称>
     */
    private <T extends AbstractExtension, S> Mono<Map<String, String>> displayNamesBy(
            Class<T> type,
            java.util.function.Function<T, S> specExtractor,
            java.util.function.Function<S, String> idExtractor,
            java.util.function.Function<S, String> nameExtractor) {
        return reactiveExtensionClient
                .listAll(type, ACTIVE_RESOURCES, Sort.unsorted())
                .map(item -> specExtractor.apply(item))
                .filter(spec -> spec != null
                        && StringUtils.hasText(idExtractor.apply(spec))
                        && StringUtils.hasText(nameExtractor.apply(spec)))
                .collectMap(idExtractor, nameExtractor);
    }

    private static <T> T lookup(Map<String, T> map, String key) {
        if (!StringUtils.hasText(key) || map == null) {
            return null;
        }
        return map.get(key);
    }

    private static String firstNonBlank(String... candidates) {
        for (var candidate : candidates) {
            if (StringUtils.hasText(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static String resolveName(Map<String, String> names, String key) {
        if (!StringUtils.hasText(key) || names == null) {
            return key;
        }
        var resolved = names.get(key);
        return StringUtils.hasText(resolved) ? resolved : key;
    }

    private static List<String> resolveNameList(List<String> ids, Map<String, String> names) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return ids.stream()
                .filter(StringUtils::hasText)
                .map(id -> resolveName(names, id))
                .filter(StringUtils::hasText)
                .toList();
    }

    private static String joinNames(List<String> ids, Map<String, String> names) {
        if (ids == null || ids.isEmpty()) {
            return null;
        }
        return ids.stream()
                .filter(StringUtils::hasText)
                .map(id -> resolveName(names, id))
                .filter(StringUtils::hasText)
                .collect(Collectors.joining(" "));
    }
}
