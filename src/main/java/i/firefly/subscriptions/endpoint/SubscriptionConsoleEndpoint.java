package i.firefly.subscriptions.endpoint;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.web.reactive.function.server.RouterFunctions.route;

import i.firefly.subscriptions.endpoint.ConsoleDtos.FoundSubscription;
import i.firefly.subscriptions.endpoint.ConsoleDtos.SortRequest;
import i.firefly.subscriptions.endpoint.ConsoleDtos.SyncChildrenRequest;
import i.firefly.subscriptions.query.PlanQuery;
import i.firefly.subscriptions.query.SettingsResourceQuery;
import i.firefly.subscriptions.query.SubscriptionQuery;
import i.firefly.subscriptions.service.SubscriptionConsoleService;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.endpoint.CustomEndpoint;
import run.halo.app.extension.GroupVersion;

/**
 * 订阅插件控制台自定义接口。
 *
 * @author firefly
 */
@Component
public class SubscriptionConsoleEndpoint implements CustomEndpoint {

    private final SubscriptionConsoleService service;

    public SubscriptionConsoleEndpoint(SubscriptionConsoleService service) {
        this.service = service;
    }

    @Override
    public RouterFunction<ServerResponse> endpoint() {
        return route().GET("/references", this::references)
                .GET("/subscriptions", this::listSubscriptions)
                .GET("/subscriptions/counts", this::subscriptionCounts)
                .GET("/subscriptions/used-plans", this::usedPlanIds)
                .GET("/subscriptions/find-using-plan", this::findUsingPlan)
                .GET("/subscriptions/{name}/summary", this::subscriptionSummary)
                .POST("/subscriptions/-/sort", this::sortSubscriptions)
                .GET("/statistics", this::statistics)
                .GET("/dashboard/upcoming", this::dashboardUpcoming)
                .GET("/append-start", this::appendStart)
                .GET("/plans", this::listPlans)
                .GET("/settings/resources", this::listSettingsResources)
                .POST("/entitlement-periods/{name}/children/sync", this::syncChildren)
                .DELETE("/entitlement-periods/{name}", this::deletePeriod)
                .build();
    }

    @Override
    public GroupVersion groupVersion() {
        return new GroupVersion("console.api.subscription.plugin.firefly.i", "v1alpha1");
    }

    private Mono<ServerResponse> references(ServerRequest request) {
        return service.getReferences().flatMap(body -> ok(body));
    }

    private Mono<ServerResponse> listSubscriptions(ServerRequest request) {
        return service.listSubscriptions(new SubscriptionQuery(request.exchange()))
                .flatMap(body -> ok(body));
    }

    private Mono<ServerResponse> subscriptionCounts(ServerRequest request) {
        return service.subscriptionCounts(request.queryParam("providerId").orElse(null))
                .flatMap(counts -> ok(Map.of("counts", counts)));
    }

    private Mono<ServerResponse> usedPlanIds(ServerRequest request) {
        return service.getUsedPlanIds(
                        request.queryParam("accountId").orElse(""),
                        request.queryParam("excludeName").orElse(null))
                .flatMap(body -> ok(body));
    }

    private Mono<ServerResponse> subscriptionSummary(ServerRequest request) {
        return service.getSubscriptionSummary(request.pathVariable("name")).flatMap(body -> ok(body));
    }

    private Mono<ServerResponse> sortSubscriptions(ServerRequest request) {
        return request.bodyToMono(SortRequest.class)
                .switchIfEmpty(Mono.error(new ServerWebInputException("Request body is required")))
                .flatMap(body -> service.sortSubscriptions(body.names()))
                .then(ServerResponse.ok().build());
    }

    private Mono<ServerResponse> findUsingPlan(ServerRequest request) {
        return service.findSubscriptionUsingPlan(
                        request.queryParam("accountId").orElse(null),
                        request.queryParam("providerId").orElse(null),
                        request.queryParam("planId").orElse(null),
                        request.queryParam("excludeName").orElse(null))
                .map(FoundSubscription::new)
                .defaultIfEmpty(new FoundSubscription(null))
                .flatMap(body -> ok(body));
    }

    private Mono<ServerResponse> statistics(ServerRequest request) {
        return service.getStatistics(
                        intParam(request, "months", SubscriptionConsoleService.DEFAULT_STATISTICS_MONTHS),
                        request.queryParam("currency").orElse(null),
                        request.queryParam("dimension").orElse(null))
                .flatMap(body -> ok(body));
    }

    private Mono<ServerResponse> dashboardUpcoming(ServerRequest request) {
        return service.getUpcoming(intParam(request, "days", 30)).flatMap(body -> ok(body));
    }

    private Mono<ServerResponse> appendStart(ServerRequest request) {
        return service.getAppendStart(
                        request.queryParam("subscriptionId").orElse(null),
                        request.queryParam("planId").orElse(null),
                        request.queryParam("accountId").orElse(null),
                        request.queryParam("providerId").orElse(null))
                .flatMap(body -> ok(body));
    }

    private Mono<ServerResponse> listPlans(ServerRequest request) {
        return service.listPlans(new PlanQuery(request.exchange())).flatMap(body -> ok(body));
    }

    private Mono<ServerResponse> listSettingsResources(ServerRequest request) {
        return service.listSettingsResources(new SettingsResourceQuery(request.exchange()))
                .flatMap(body -> ok(body));
    }

    private Mono<ServerResponse> syncChildren(ServerRequest request) {
        return request.bodyToMono(SyncChildrenRequest.class)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Request body is required")))
                .flatMap(body -> service.syncChildren(request.pathVariable("name"), body))
                .flatMap(result -> ok(result));
    }

    private Mono<ServerResponse> deletePeriod(ServerRequest request) {
        return service.deletePeriodCascade(request.pathVariable("name")).flatMap(result -> ok(result));
    }

    private static int intParam(ServerRequest request, String name, int defaultValue) {
        return request.queryParam(name)
                .map(value -> {
                    try {
                        return Integer.parseInt(value);
                    } catch (NumberFormatException e) {
                        return defaultValue;
                    }
                })
                .orElse(defaultValue);
    }

    private static Mono<ServerResponse> ok(Object body) {
        return ServerResponse.ok().contentType(APPLICATION_JSON).bodyValue(body);
    }
}
