package i.firefly.subscriptions.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import i.firefly.subscriptions.service.SubscriptionConsoleService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import run.halo.mcpserver.api.McpToolDefinition;
import run.halo.mcpserver.api.McpToolInvocation;

class SubscriptionMcpToolProviderTest {

    private final SubscriptionMcpQueryService queryService = mock(SubscriptionMcpQueryService.class);

    private final SubscriptionMcpCommandService commandService = mock(SubscriptionMcpCommandService.class);

    private final SubscriptionConsoleService consoleService = mock(SubscriptionConsoleService.class);

    private final SubscriptionMcpToolProvider provider =
            new SubscriptionMcpToolProvider(queryService, commandService, consoleService);

    @Test
    void toolsExposeStableLocalNamesAndObjectSchemas() {
        var tools = provider.tools().collectList().block();

        assertThat(tools).isNotNull();
        assertThat(tools)
                .extracting(McpToolDefinition::name)
                .containsExactly(
                        "list_subscriptions",
                        "get_subscription",
                        "list_entitlement_periods",
                        "list_transactions",
                        "list_upcoming",
                        "get_statistics",
                        "list_catalog",
                        "create_subscription",
                        "update_subscription",
                        "delete_subscription",
                        "create_entitlement_period",
                        "update_entitlement_period",
                        "delete_entitlement_period",
                        "create_transaction",
                        "delete_transaction");
        assertThat(tools).extracting(McpToolDefinition::name).doesNotHaveDuplicates();
        assertThat(tools).allSatisfy(tool -> {
            assertThat(tool.name()).matches("[a-z][a-z0-9_]*");
            assertThat(tool.inputSchema()).containsEntry("type", "object");
            assertThat(tool.displayTitle()).isNotBlank();
            assertThat(tool.category()).isNotBlank();
        });
    }

    @Test
    void readOnlyToolsDeclareReadOnlyHints() {
        var tool = find("list_subscriptions");

        assertThat(tool.annotations().readOnlyHint()).isTrue();
        assertThat(tool.annotations().destructiveHint()).isFalse();
    }

    @Test
    void deleteToolsDeclareDestructiveHints() {
        assertThat(find("delete_subscription").annotations().destructiveHint()).isTrue();
        assertThat(find("delete_entitlement_period").annotations().destructiveHint())
                .isTrue();
        assertThat(find("delete_transaction").annotations().destructiveHint()).isTrue();
    }

    @Test
    void listSubscriptionsAppliesPagingDefaults() {
        when(queryService.listSubscriptions(null, null, null, 1, 20))
                .thenReturn(Mono.just(Map.of("total", 0, "items", List.of())));

        var result = find("list_subscriptions")
                .handler()
                .execute(new McpToolInvocation("list_subscriptions", Map.of()))
                .block();

        assertThat(result).isNotNull();
        assertThat(result.error()).isFalse();
        assertThat(result.structuredContent()).containsEntry("total", 0);
    }

    @Test
    void handlerRejectsMissingRequiredArguments() {
        var result = find("get_subscription")
                .handler()
                .execute(new McpToolInvocation("get_subscription", Map.of()))
                .block();

        assertThat(result).isNotNull();
        assertThat(result.error()).isTrue();
        assertThat(result.textContent()).contains("INVALID_ARGUMENT");
    }

    @Test
    void handlerMapsExpectedFailuresToToolErrors() {
        when(commandService.deleteSubscription(eq("missing"), eq(false)))
                .thenReturn(Mono.error(SubscriptionMcpException.notFound("Subscription", "missing")));

        var result = find("delete_subscription")
                .handler()
                .execute(new McpToolInvocation("delete_subscription", Map.of("name", "missing")))
                .block();

        assertThat(result).isNotNull();
        assertThat(result.error()).isTrue();
        assertThat(result.textContent()).contains("NOT_FOUND");
    }

    private McpToolDefinition find(String name) {
        var tool = provider.tools()
                .filter(definition -> definition.name().equals(name))
                .next()
                .block();
        assertThat(tool).isNotNull();
        return tool;
    }
}
