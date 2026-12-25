package i.firefly.subscriptions.mcp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Map;

/** MCP 工具参数的取值与校验辅助方法。 */
final class SubscriptionMcpArguments {

    private SubscriptionMcpArguments() {}

    static boolean has(Map<String, Object> arguments, String name) {
        return arguments != null && arguments.containsKey(name);
    }

    static String text(Map<String, Object> arguments, String name) {
        var value = arguments == null ? null : arguments.get(name);
        if (value == null) {
            return null;
        }
        var text = String.valueOf(value).strip();
        return text.isEmpty() ? null : text;
    }

    static String requireText(Map<String, Object> arguments, String name) {
        var value = text(arguments, name);
        if (value == null) {
            throw SubscriptionMcpException.invalid(name + " is required");
        }
        return value;
    }

    static int integer(Map<String, Object> arguments, String name, int defaultValue) {
        var value = integer(arguments, name);
        return value == null ? defaultValue : value;
    }

    static Integer integer(Map<String, Object> arguments, String name) {
        var value = number(arguments, name);
        return value == null ? null : value.intValue();
    }

    static Double decimal(Map<String, Object> arguments, String name) {
        var value = number(arguments, name);
        return value == null ? null : value.doubleValue();
    }

    static boolean flag(Map<String, Object> arguments, String name, boolean defaultValue) {
        var value = flag(arguments, name);
        return value == null ? defaultValue : value;
    }

    static Boolean flag(Map<String, Object> arguments, String name) {
        var value = arguments == null ? null : arguments.get(name);
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        var text = String.valueOf(value).strip();
        if ("true".equalsIgnoreCase(text)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(text)) {
            return Boolean.FALSE;
        }
        throw SubscriptionMcpException.invalid(name + " must be a boolean");
    }

    static OffsetDateTime timestamp(Map<String, Object> arguments, String name) {
        var value = text(arguments, name);
        if (value == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value);
        } catch (DateTimeParseException ignored) {
            // 继续尝试不带时区的本地时间与纯日期格式
        }
        try {
            return LocalDateTime.parse(value).atZone(ZoneId.systemDefault()).toOffsetDateTime();
        } catch (DateTimeParseException ignored) {
            // 继续尝试纯日期格式
        }
        try {
            return LocalDate.parse(value).atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime();
        } catch (DateTimeParseException e) {
            throw SubscriptionMcpException.invalid(name + " must be an ISO-8601 date-time or date, but was " + value);
        }
    }

    private static Number number(Map<String, Object> arguments, String name) {
        var value = arguments == null ? null : arguments.get(name);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number;
        }
        var text = String.valueOf(value).strip();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException e) {
            throw SubscriptionMcpException.invalid(name + " must be a number");
        }
    }
}
