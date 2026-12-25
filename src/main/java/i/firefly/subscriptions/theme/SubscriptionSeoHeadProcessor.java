package i.firefly.subscriptions.theme;

import i.firefly.subscriptions.common.Messages;
import i.firefly.subscriptions.vo.SubscriptionVo;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.ITemplateContext;
import org.thymeleaf.context.IWebContext;
import org.thymeleaf.model.AttributeValueQuotes;
import org.thymeleaf.model.IModel;
import org.thymeleaf.model.IModelFactory;
import org.thymeleaf.model.IStandaloneElementTag;
import org.thymeleaf.processor.element.IElementModelStructureHandler;
import org.thymeleaf.web.IWebExchange;
import org.thymeleaf.web.IWebRequest;
import reactor.core.publisher.Mono;
import run.halo.app.localization.ResourcePresentationService;
import run.halo.app.plugin.ReactiveSettingFetcher;
import run.halo.app.theme.dialect.TemplateHeadProcessor;
import run.halo.app.theme.router.ModelConst;

/**
 * 为订阅主题页面注入 SEO 标签（canonical、Open Graph、Twitter Card、description）。
 *
 * @author firefly
 */
@Slf4j
@Component
@Order(100)
@RequiredArgsConstructor
public class SubscriptionSeoHeadProcessor implements TemplateHeadProcessor {

    static final String SETTING_GROUP = "theme";

    private static final String LIST_TEMPLATE_ID = "plugin:plugin-subscriptions:" + SubscriptionPageModel.TEMPLATE_NAME;

    private static final String DETAIL_TEMPLATE_ID =
            "plugin:plugin-subscriptions:" + SubscriptionPageModel.DETAIL_TEMPLATE_NAME;

    private final ReactiveSettingFetcher settingFetcher;

    private final ResourcePresentationService presentationService;

    @Override
    public Mono<Void> process(ITemplateContext context, IModel model, IElementModelStructureHandler structureHandler) {
        var templateId = getTemplateId(context);
        if (templateId == null) {
            return Mono.empty();
        }

        if (!LIST_TEMPLATE_ID.equals(templateId) && !DETAIL_TEMPLATE_ID.equals(templateId)) {
            return Mono.empty();
        }

        var locale = context.getLocale();

        return settingFetcher
                .fetch(SETTING_GROUP, ThemeSeoSetting.class)
                .defaultIfEmpty(ThemeSeoSetting.defaults())
                .flatMap(setting -> {
                    if (!setting.isEnabled()) {
                        return Mono.empty();
                    }
                    var sourceUrl = buildCurrentUrl(context);
                    return presentationService
                            .presentUrl(sourceUrl)
                            .defaultIfEmpty(sourceUrl)
                            .doOnNext(currentUrl -> {
                                try {
                                    injectSeoTags(context, model, templateId, currentUrl, locale);
                                } catch (Exception e) {
                                    log.warn("Failed to inject SEO tags for template: {}", templateId, e);
                                }
                            })
                            .then();
                });
    }

    private void injectSeoTags(
            ITemplateContext context, IModel model, String templateId, String currentUrl, Locale locale) {
        IModelFactory factory = context.getModelFactory();
        var siteTitle = getSiteTitle(context);

        if (LIST_TEMPLATE_ID.equals(templateId)) {
            injectListPageSeo(factory, model, currentUrl, siteTitle, locale);
        } else if (DETAIL_TEMPLATE_ID.equals(templateId)) {
            var subscription = getSubscriptionFromContext(context);
            if (subscription != null) {
                injectDetailPageSeo(factory, model, currentUrl, siteTitle, subscription, locale);
            } else {
                injectListPageSeo(factory, model, currentUrl, siteTitle, locale);
            }
        }
    }

    private void injectListPageSeo(
            IModelFactory factory, IModel model, String currentUrl, String siteTitle, Locale locale) {
        var title = Messages.get(locale, "seo.list.title") + (siteTitle != null ? " - " + siteTitle : "");
        var description = Messages.get(locale, "seo.list.description");

        addTag(
                model,
                factory.createStandaloneElementTag(
                        "link",
                        Map.of("rel", "canonical", "href", currentUrl),
                        AttributeValueQuotes.DOUBLE,
                        false,
                        true));

        addTag(
                model,
                factory.createStandaloneElementTag(
                        "meta",
                        Map.of("name", "description", "content", description),
                        AttributeValueQuotes.DOUBLE,
                        false,
                        true));

        addOpenGraphTags(factory, model, currentUrl, siteTitle, title, description, null);
        addTwitterCardTags(factory, model, title, description, null);
    }

    private void injectDetailPageSeo(
            IModelFactory factory,
            IModel model,
            String currentUrl,
            String siteTitle,
            SubscriptionVo subscription,
            Locale locale) {
        var provider = subscription.getProvider();
        var planName = subscription.getPlanName();
        var title = provider != null && planName != null
                ? provider + " - " + planName + (siteTitle != null ? " - " + siteTitle : "")
                : (subscription.getAccountName() != null
                        ? subscription.getAccountName() + (siteTitle != null ? " - " + siteTitle : "")
                        : siteTitle);
        var description = buildDescription(subscription, locale);
        var image = resolveImageUrl(subscription);

        addTag(
                model,
                factory.createStandaloneElementTag(
                        "link",
                        Map.of("rel", "canonical", "href", currentUrl),
                        AttributeValueQuotes.DOUBLE,
                        false,
                        true));

        addTag(
                model,
                factory.createStandaloneElementTag(
                        "meta",
                        Map.of("name", "description", "content", description),
                        AttributeValueQuotes.DOUBLE,
                        false,
                        true));

        addOpenGraphTags(factory, model, currentUrl, siteTitle, title, description, image);
        addTwitterCardTags(factory, model, title, description, image);
    }

    private void addOpenGraphTags(
            IModelFactory factory,
            IModel model,
            String url,
            String siteName,
            String title,
            String description,
            String image) {
        addTag(
                model,
                factory.createStandaloneElementTag(
                        "meta",
                        Map.of("property", "og:type", "content", "website"),
                        AttributeValueQuotes.DOUBLE,
                        false,
                        true));

        addTag(
                model,
                factory.createStandaloneElementTag(
                        "meta",
                        Map.of("property", "og:title", "content", title),
                        AttributeValueQuotes.DOUBLE,
                        false,
                        true));

        addTag(
                model,
                factory.createStandaloneElementTag(
                        "meta",
                        Map.of("property", "og:url", "content", url),
                        AttributeValueQuotes.DOUBLE,
                        false,
                        true));

        if (siteName != null) {
            addTag(
                    model,
                    factory.createStandaloneElementTag(
                            "meta",
                            Map.of("property", "og:site_name", "content", siteName),
                            AttributeValueQuotes.DOUBLE,
                            false,
                            true));
        }

        if (description != null && !description.isEmpty()) {
            addTag(
                    model,
                    factory.createStandaloneElementTag(
                            "meta",
                            Map.of("property", "og:description", "content", description),
                            AttributeValueQuotes.DOUBLE,
                            false,
                            true));
        }

        if (image != null && !image.isEmpty()) {
            addTag(
                    model,
                    factory.createStandaloneElementTag(
                            "meta",
                            Map.of("property", "og:image", "content", image),
                            AttributeValueQuotes.DOUBLE,
                            false,
                            true));
        }
    }

    private void addTwitterCardTags(
            IModelFactory factory, IModel model, String title, String description, String image) {
        addTag(
                model,
                factory.createStandaloneElementTag(
                        "meta",
                        Map.of(
                                "name",
                                "twitter:card",
                                "content",
                                (image != null && !image.isEmpty()) ? "summary_large_image" : "summary"),
                        AttributeValueQuotes.DOUBLE,
                        false,
                        true));

        addTag(
                model,
                factory.createStandaloneElementTag(
                        "meta",
                        Map.of("name", "twitter:title", "content", title),
                        AttributeValueQuotes.DOUBLE,
                        false,
                        true));

        if (description != null && !description.isEmpty()) {
            addTag(
                    model,
                    factory.createStandaloneElementTag(
                            "meta",
                            Map.of("name", "twitter:description", "content", description),
                            AttributeValueQuotes.DOUBLE,
                            false,
                            true));
        }

        if (image != null && !image.isEmpty()) {
            addTag(
                    model,
                    factory.createStandaloneElementTag(
                            "meta",
                            Map.of("name", "twitter:image", "content", image),
                            AttributeValueQuotes.DOUBLE,
                            false,
                            true));
        }
    }

    private void addTag(IModel model, IStandaloneElementTag tag) {
        model.add(tag);
    }

    String buildDescription(SubscriptionVo subscription, Locale locale) {
        var provider = subscription.getProvider();
        var planName = subscription.getPlanName();
        var builder = new StringBuilder();
        if (provider != null) {
            builder.append(Messages.get(locale, "seo.detail.provider", provider));
        }
        if (planName != null) {
            if (builder.isEmpty()) {
                builder.append(Messages.get(locale, "seo.detail.planOnly", planName));
            } else {
                builder.append(Messages.get(locale, "seo.detail.separator"))
                        .append(Messages.get(locale, "seo.detail.plan", planName));
            }
        }
        var planDescription = subscription.getPlanDescription();
        if (planDescription != null && !planDescription.isEmpty()) {
            if (!builder.isEmpty()) {
                builder.append(Messages.get(locale, "seo.detail.planDescriptionSeparator"));
            }
            builder.append(planDescription);
        }
        if (builder.isEmpty()) {
            builder.append(Messages.get(locale, "seo.detail.empty"));
        }
        return truncate(builder.toString(), 160);
    }

    private String resolveImageUrl(SubscriptionVo subscription) {
        // 优先使用订阅图标
        if (subscription.getIconImage() != null && !subscription.getIconImage().isEmpty()) {
            return subscription.getIconImage();
        }
        // 其次使用供应商图标
        if (subscription.getProviderIconImage() != null
                && !subscription.getProviderIconImage().isEmpty()) {
            return subscription.getProviderIconImage();
        }
        // 最后使用账户头像
        if (subscription.getAccountAvatarImage() != null
                && !subscription.getAccountAvatarImage().isEmpty()) {
            return subscription.getAccountAvatarImage();
        }
        return null;
    }

    private String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength - 3) + "...";
    }

    private String getTemplateId(ITemplateContext context) {
        try {
            Object templateId = context.getVariable(ModelConst.TEMPLATE_ID);
            return templateId != null ? templateId.toString() : null;
        } catch (Exception e) {
            log.debug("Failed to get templateId from context", e);
            return null;
        }
    }

    private SubscriptionVo getSubscriptionFromContext(ITemplateContext context) {
        try {
            Object subscription = context.getVariable("subscription");
            if (subscription instanceof SubscriptionVo vo) {
                return vo;
            }
        } catch (Exception e) {
            log.debug("Failed to get subscription from context", e);
        }
        return null;
    }

    private String getSiteTitle(ITemplateContext context) {
        try {
            Object site = context.getVariable("site");
            if (site instanceof Map<?, ?> siteMap && siteMap.containsKey("title")) {
                Object title = siteMap.get("title");
                if (title != null) {
                    return title.toString();
                }
            }
        } catch (Exception e) {
            log.debug("Failed to get site title from context", e);
        }
        return null;
    }

    private String buildCurrentUrl(ITemplateContext context) {
        try {
            if (context instanceof IWebContext webContext) {
                IWebExchange exchange = webContext.getExchange();
                if (exchange != null) {
                    IWebRequest request = exchange.getRequest();
                    if (request != null) {
                        String requestUrl = request.getRequestURL();
                        if (requestUrl != null) {
                            var queryString = request.getQueryString();
                            if (queryString != null && !queryString.isEmpty()) {
                                return requestUrl + "?" + queryString;
                            }
                            return requestUrl;
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.debug("Failed to get request URL from context", e);
        }
        return "/subscriptions";
    }

    /** SEO 相关主题设置。 */
    public record ThemeSeoSetting(Boolean seoEnabled) {

        public static ThemeSeoSetting defaults() {
            return new ThemeSeoSetting(true);
        }

        public boolean isEnabled() {
            return seoEnabled == null || seoEnabled;
        }
    }
}
