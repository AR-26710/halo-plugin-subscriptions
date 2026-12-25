package i.firefly.subscriptions.mcp;

/**
 * 可以安全返回给 MCP 调用方的预期内错误。
 *
 * <p>MCP 工具 Provider 会把该异常转换成 {@code McpToolResult.error(code, message)}，因此错误码必须保持稳定。
 *
 * @author firefly
 */
class SubscriptionMcpException extends RuntimeException {

    static final String INVALID_ARGUMENT = "INVALID_ARGUMENT";

    static final String NOT_FOUND = "NOT_FOUND";

    static final String CONFLICT = "CONFLICT";

    private final String code;

    SubscriptionMcpException(String code, String message) {
        super(message);
        this.code = code;
    }

    String code() {
        return code;
    }

    static SubscriptionMcpException invalid(String message) {
        return new SubscriptionMcpException(INVALID_ARGUMENT, message);
    }

    static SubscriptionMcpException notFound(String type, String name) {
        return new SubscriptionMcpException(NOT_FOUND, type + " " + name + " not found");
    }

    static SubscriptionMcpException conflict(String message) {
        return new SubscriptionMcpException(CONFLICT, message);
    }
}
