package i.firefly.subscriptions.theme;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import i.firefly.subscriptions.finders.SubscriptionFinder;
import i.firefly.subscriptions.model.Subscription;
import i.firefly.subscriptions.vo.SubscriptionVo;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.reactive.function.server.MockServerRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListResult;
import run.halo.app.plugin.ReactiveSettingFetcher;
import run.halo.app.theme.TemplateNameResolver;

class SubscriptionThemeRouterTest {

    private final TemplateNameResolver templateNameResolver = mock(TemplateNameResolver.class);

    private final SubscriptionFinder subscriptionFinder = mock(SubscriptionFinder.class);

    private final ReactiveSettingFetcher settingFetcher = mock(ReactiveSettingFetcher.class);

    private final SubscriptionThemeRouter router =
            new SubscriptionThemeRouter(templateNameResolver, subscriptionFinder, settingFetcher);

    @BeforeEach
    void setUp() {
        when(settingFetcher.fetch(
                        eq(SubscriptionThemeRouter.SETTING_GROUP), eq(SubscriptionThemeRouter.ThemeSetting.class)))
                .thenReturn(Mono.empty());
    }

    @Test
    void rendersListWhenThemeTemplateAvailable() {
        when(templateNameResolver.isTemplateAvailableInTheme(any(), eq("subscriptions")))
                .thenReturn(Mono.just(true));
        var subscription =
                SubscriptionVo.builder().id("sub-1").planName("Netflix").build();
        when(subscriptionFinder.list(1, 10)).thenReturn(Mono.just(new ListResult<>(1, 10, 1, List.of(subscription))));

        var response = handle("/subscriptions");

        assertThat(response.statusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void usesConfiguredPageSize() {
        when(settingFetcher.fetch(
                        eq(SubscriptionThemeRouter.SETTING_GROUP), eq(SubscriptionThemeRouter.ThemeSetting.class)))
                .thenReturn(Mono.just(new SubscriptionThemeRouter.ThemeSetting(20)));
        when(templateNameResolver.isTemplateAvailableInTheme(any(), eq("subscriptions")))
                .thenReturn(Mono.just(true));
        when(subscriptionFinder.list(2, 20)).thenReturn(Mono.just(new ListResult<>(2, 20, 0, List.of())));

        var response = handle("/subscriptions/page/2");

        assertThat(response.statusCode()).isEqualTo(HttpStatus.OK);
        verify(subscriptionFinder).list(2, 20);
    }

    @Test
    void returnsNotFoundWhenListTemplateMissing() {
        when(templateNameResolver.isTemplateAvailableInTheme(any(), eq("subscriptions")))
                .thenReturn(Mono.just(false));

        var response = handle("/subscriptions");

        assertThat(response.statusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verifyNoInteractions(subscriptionFinder);
    }

    @Test
    void rendersRequestedPageFromPath() {
        when(templateNameResolver.isTemplateAvailableInTheme(any(), eq("subscriptions")))
                .thenReturn(Mono.just(true));
        when(subscriptionFinder.list(2, 10)).thenReturn(Mono.just(new ListResult<>(2, 10, 0, List.of())));

        var response = handle("/subscriptions/page/2");

        assertThat(response.statusCode()).isEqualTo(HttpStatus.OK);
        verify(subscriptionFinder).list(2, 10);
    }

    @Test
    void invalidPageFallsBackToDefault() {
        when(templateNameResolver.isTemplateAvailableInTheme(any(), eq("subscriptions")))
                .thenReturn(Mono.just(true));
        when(subscriptionFinder.list(1, 10)).thenReturn(Mono.just(new ListResult<>(1, 10, 0, List.of())));

        var response = handle("/subscriptions/page/0");

        assertThat(response.statusCode()).isEqualTo(HttpStatus.OK);
        verify(subscriptionFinder).list(1, 10);
    }

    @Test
    void rendersDetailWhenRecordAndTemplateExist() {
        var subscription =
                SubscriptionVo.builder().id("sub-1").planName("Netflix").build();
        when(subscriptionFinder.get("sub-1")).thenReturn(Mono.just(subscription));
        when(subscriptionFinder.listTransactions("sub-1")).thenReturn(Flux.empty());
        when(templateNameResolver.isTemplateAvailableInTheme(any(), eq("subscription")))
                .thenReturn(Mono.just(true));

        var response = handle("/subscriptions/sub-1");

        assertThat(response.statusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void returnsNotFoundWhenDetailRecordMissing() {
        when(subscriptionFinder.get("missing")).thenReturn(Mono.empty());

        var response = handle("/subscriptions/missing");

        assertThat(response.statusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verifyNoInteractions(templateNameResolver);
    }

    @Test
    void returnsNotFoundWhenDetailTemplateMissing() {
        var subscription =
                SubscriptionVo.builder().id("sub-1").planName("Netflix").build();
        when(subscriptionFinder.get("sub-1")).thenReturn(Mono.just(subscription));
        when(subscriptionFinder.listTransactions("sub-1")).thenReturn(Flux.empty());
        when(templateNameResolver.isTemplateAvailableInTheme(any(), eq("subscription")))
                .thenReturn(Mono.just(false));

        var response = handle("/subscriptions/sub-1");

        assertThat(response.statusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    private static Map<String, String> derivePathVariables(String path) {
        var segments = URI.create(path).getPath().split("/");
        if (segments.length == 4 && "subscriptions".equals(segments[1]) && "page".equals(segments[2])) {
            return Map.of("page", segments[3]);
        }
        if (segments.length == 3 && "subscriptions".equals(segments[1])) {
            return Map.of("name", segments[2]);
        }
        return Map.of();
    }

    private ServerResponse handle(String path) {
        var exchange =
                MockServerWebExchange.from(MockServerHttpRequest.get(path).build());
        var builder = MockServerRequest.builder()
                .method(HttpMethod.GET)
                .uri(URI.create(path))
                .exchange(exchange);
        derivePathVariables(path).forEach(builder::pathVariable);
        var request = builder.build();
        var handler = router.subscriptionThemeRouterFunction().route(request).block();
        assertThat(handler).isNotNull();
        var response = handler.handle(request).block();
        assertThat(response).isNotNull();
        return response;
    }
}
