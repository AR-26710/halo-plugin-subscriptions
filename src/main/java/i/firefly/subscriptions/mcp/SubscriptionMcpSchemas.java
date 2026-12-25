package i.firefly.subscriptions.mcp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 订阅 MCP 工具的 JSON Schema 构造辅助方法。 */
final class SubscriptionMcpSchemas {

    private SubscriptionMcpSchemas() {}

    static Map<String, Object> object(Map<String, Object> properties, List<String> required) {
        return Map.of("type", "object", "properties", properties, "required", required, "additionalProperties", false);
    }

    static Map<String, Object> text(String description) {
        return Map.of("type", "string", "description", description);
    }

    static Map<String, Object> choice(String description, List<String> values) {
        return Map.of("type", "string", "description", description, "enum", values);
    }

    static Map<String, Object> integer(String description, Integer minimum, Integer maximum) {
        var schema = new LinkedHashMap<String, Object>();
        schema.put("type", "integer");
        schema.put("description", description);
        if (minimum != null) {
            schema.put("minimum", minimum);
        }
        if (maximum != null) {
            schema.put("maximum", maximum);
        }
        return schema;
    }

    static Map<String, Object> amount(String description) {
        return Map.of("type", "number", "description", description, "minimum", 0);
    }

    static Map<String, Object> flag(String description) {
        return Map.of("type", "boolean", "description", description);
    }

    static Map<String, Object> timestamp(String description) {
        return Map.of(
                "type",
                "string",
                "description",
                description + " Accepts an ISO-8601 date-time with offset, or a plain date such as 2026-01-31.");
    }
}
