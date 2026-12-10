package i.firefly.subscriptions.theme;

import static org.springframework.web.reactive.function.server.RouterFunctions.route;

import i.firefly.subscriptions.finders.SubscriptionFinder;
import i.firefly.subscriptions.query.PageParams;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import run.halo.app.plugin.ReactiveSettingFetcher;
import run.halo.app.theme.TemplateNameResolver;

/**
 * 提供主题端订阅列表与详情页面。
 *
 * <p>模板由主题提供（{@code subscriptions.html}、{@code subscription.html}）。插件不提供内置模板， 主题未提供对应模板时返回 404。
 *
 * @author firefly
 */
@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
public class SubscriptionThemeRouter {

    static final String SETTING_GROUP = "theme";

    private final TemplateNameResolver templateNameResolver;

    private final SubscriptionFinder subscriptionFinder;

    private final ReactiveSettingFetcher settingFetcher;

    @Bean
    RouterFunction<ServerResponse> subscriptionThemeRouterFunction() {
        return route().GET("/subscriptions", this::renderSubscriptionListPage)
                .GET("/subscriptions/page/{page}", this::renderSubscriptionListPage)
                .GET("/subscriptions/{name}", this::renderSubscriptionDetailPage)
                .build();
    }

    private Mono<ServerResponse> renderSubscriptionListPage(ServerRequest request) {
        var page = positiveInt(Optional.ofNullable(request.pathVariables().get("page")), 1);
        return renderThemeTemplate(
                request,
                SubscriptionPageModel.TEMPLATE_NAME,
                () -> listPageSize()
                        .flatMap(size -> subscriptionFinder.list(page, size).map(SubscriptionPageModel::listModel)));
    }

    private Mono<Integer> listPageSize() {
        return settingFetcher
                .fetch(SETTING_GROUP, ThemeSetting.class)
                .defaultIfEmpty(ThemeSetting.defaults())
                .map(ThemeSetting::pageSizeOrDefault);
    }

    public record ThemeSetting(Integer pageSize) {

        private static ThemeSetting defaults() {
            return new ThemeSetting(PageParams.DEFAULT_PAGE_SIZE);
        }

        private int pageSizeOrDefault() {
            return PageParams.normalizeSize(pageSize);
        }
    }

    private Mono<ServerResponse> renderSubscriptionDetailPage(ServerRequest request) {
        return subscriptionFinder
                .get(request.pathVariable("name"))
                .flatMap(subscription -> subscriptionFinder
                        .listTransactions(subscription.getId())
                        .collectList()
                        .flatMap(transactions -> renderThemeTemplate(
                                request,
                                SubscriptionPageModel.DETAIL_TEMPLATE_NAME,
                                () -> Mono.just(SubscriptionPageModel.detailModel(subscription, transactions)))))
                .switchIfEmpty(Mono.defer(() -> ServerResponse.notFound().build()));
    }

    private Mono<ServerResponse> renderThemeTemplate(
            ServerRequest request, String templateName, Supplier<Mono<Map<String, Object>>> modelSupplier) {
        return templateNameResolver
                .isTemplateAvailableInTheme(request.exchange(), templateName)
                .filter(Boolean::booleanValue)
                .flatMap(available ->
                        modelSupplier.get().flatMap(model -> ServerResponse.ok().render(templateName, model)))
                .switchIfEmpty(Mono.defer(() -> ServerResponse.notFound().build()));
    }

    private static int positiveInt(Optional<String> value, int defaultValue) {
        return value.map(raw -> {
                    try {
                        var parsed = Integer.parseInt(raw);
                        return parsed > 0 ? parsed : defaultValue;
                    } catch (NumberFormatException e) {
                        return defaultValue;
                    }
                })
                .orElse(defaultValue);
    }
}
