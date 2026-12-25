package i.firefly.subscriptions.mcp;

import i.firefly.subscriptions.service.SubscriptionConsoleService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import run.halo.app.extension.ReactiveExtensionClient;

/**
 * 在 Halo MCP Server 可用时注册订阅工具 Provider。
 *
 * <p>条件使用类名字符串，MCP Server 未安装时订阅插件的类路径中没有该 API，配置类会被跳过，插件仍可独立启用。
 *
 * @author firefly
 */
@Configuration
@ConditionalOnClass(name = "run.halo.mcpserver.api.McpToolProvider")
public class SubscriptionMcpConfiguration {

    @Bean
    SubscriptionMcpQueryService subscriptionMcpQueryService(ReactiveExtensionClient client) {
        return new SubscriptionMcpQueryService(client);
    }

    @Bean
    SubscriptionMcpCommandService subscriptionMcpCommandService(
            ReactiveExtensionClient client,
            SubscriptionConsoleService consoleService,
            SubscriptionMcpQueryService queryService) {
        return new SubscriptionMcpCommandService(client, consoleService, queryService);
    }

    @Bean
    SubscriptionMcpToolProvider subscriptionMcpToolProvider(
            SubscriptionMcpQueryService queryService,
            SubscriptionMcpCommandService commandService,
            SubscriptionConsoleService consoleService) {
        return new SubscriptionMcpToolProvider(queryService, commandService, consoleService);
    }
}
