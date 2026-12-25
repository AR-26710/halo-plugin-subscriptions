package i.firefly.subscriptions.mcp;

import static i.firefly.subscriptions.mcp.SubscriptionMcpSchemas.amount;
import static i.firefly.subscriptions.mcp.SubscriptionMcpSchemas.choice;
import static i.firefly.subscriptions.mcp.SubscriptionMcpSchemas.flag;
import static i.firefly.subscriptions.mcp.SubscriptionMcpSchemas.integer;
import static i.firefly.subscriptions.mcp.SubscriptionMcpSchemas.object;
import static i.firefly.subscriptions.mcp.SubscriptionMcpSchemas.text;
import static i.firefly.subscriptions.mcp.SubscriptionMcpSchemas.timestamp;

import i.firefly.subscriptions.common.BillingCycles;
import i.firefly.subscriptions.common.Currencies;
import i.firefly.subscriptions.service.SubscriptionConsoleService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.mcpserver.api.McpToolAnnotations;
import run.halo.mcpserver.api.McpToolDefinition;
import run.halo.mcpserver.api.McpToolHandler;
import run.halo.mcpserver.api.McpToolInvocation;
import run.halo.mcpserver.api.McpToolProvider;
import run.halo.mcpserver.api.McpToolResult;

/**
 * 向 Halo MCP Server 贡献订阅记录相关工具。
 *
 * <p>工具只声明插件内唯一的本地 snake_case 名称，MCP Server 会按所属插件生成协议名称。所有工具都通过访问密钥的工具白名单授权， 管理端可以在「MCP 服务」中按分类挑选。
 *
 * @author firefly
 */
public class SubscriptionMcpToolProvider implements McpToolProvider {

    private static final String CATEGORY_QUERY = "订阅查询";

    private static final String CATEGORY_SUBSCRIPTION = "订阅管理";

    private static final String CATEGORY_PERIOD = "权益周期";

    private static final String CATEGORY_TRANSACTION = "交易记录";

    private static final String CATEGORY_CATALOG = "配置数据";

    private static final int DEFAULT_PAGE_SIZE = 20;

    private static final List<String> PERIOD_TYPES =
            List.of("trial", "promotional", "regular", "extension", "manual_adjustment", "gift", "compensation");

    private static final List<String> PERIOD_SOURCES = List.of(
            "purchase",
            "trial_signup",
            "auto_renewal",
            "manual_renewal",
            "gift",
            "promotion",
            "manual_adjustment",
            "compensation",
            "refund");

    private static final List<String> PERIOD_STATUSES = List.of("pending", "active", "expired", "revoked", "paused");

    private static final List<String> TRANSACTION_TYPES = List.of(
            "charge", "refund", "partial_refund", "gift", "manual_adjustment", "trial_conversion", "usage_credit");

    private static final List<String> PRICE_TYPES =
            List.of("standard", "promotional", "discounted", "trial", "free", "custom");

    private static final List<String> TRANSACTION_STATUSES =
            List.of("pending", "completed", "failed", "cancelled", "refunded", "partially_refunded", "processing");

    private static final List<String> BILLING_CYCLES = List.of(
            BillingCycles.DAILY,
            BillingCycles.WEEKLY,
            BillingCycles.MONTHLY,
            BillingCycles.QUARTERLY,
            BillingCycles.SEMI_ANNUAL,
            BillingCycles.YEARLY,
            BillingCycles.CUSTOM,
            BillingCycles.ONE_TIME,
            BillingCycles.USAGE_BASED);

    private final SubscriptionMcpQueryService queryService;

    private final SubscriptionMcpCommandService commandService;

    private final SubscriptionConsoleService consoleService;

    public SubscriptionMcpToolProvider(
            SubscriptionMcpQueryService queryService,
            SubscriptionMcpCommandService commandService,
            SubscriptionConsoleService consoleService) {
        this.queryService = queryService;
        this.commandService = commandService;
        this.consoleService = consoleService;
    }

    @Override
    public Flux<McpToolDefinition> tools() {
        return Flux.just(
                listSubscriptions(),
                getSubscription(),
                listEntitlementPeriods(),
                listTransactions(),
                listUpcoming(),
                getStatistics(),
                listCatalog(),
                createSubscription(),
                updateSubscription(),
                deleteSubscription(),
                createEntitlementPeriod(),
                updateEntitlementPeriod(),
                deleteEntitlementPeriod(),
                createTransaction(),
                deleteTransaction());
    }

    private McpToolDefinition listSubscriptions() {
        var properties = Map.<String, Object>of(
                "keyword",
                        text(
                                "Optional keyword matched against subscription name, provider name, account name and plan name."),
                "providerId", text("Optional provider resource name."),
                "accountId", text("Optional account resource name."),
                "page", integer("Page number starting from 1.", 1, null),
                "size", integer("Page size between 1 and 200.", 1, 200));
        return definition(
                "list_subscriptions",
                "List subscriptions",
                "List subscription records with paging and optional keyword, provider and account filters. Each item contains the current entitlement period and resolved provider, account and plan names.",
                "查询订阅列表",
                "分页查询订阅记录，支持关键字、供应商与账户过滤，并返回当前权益周期。",
                CATEGORY_QUERY,
                readOnly("List subscriptions"),
                object(properties, List.of()),
                invocation -> {
                    var args = invocation.arguments();
                    return queryService.listSubscriptions(
                            SubscriptionMcpArguments.text(args, "keyword"),
                            SubscriptionMcpArguments.text(args, "providerId"),
                            SubscriptionMcpArguments.text(args, "accountId"),
                            SubscriptionMcpArguments.integer(args, "page", 1),
                            SubscriptionMcpArguments.integer(args, "size", DEFAULT_PAGE_SIZE));
                });
    }

    private McpToolDefinition getSubscription() {
        var properties = Map.<String, Object>of(
                "name", text("Subscription resource name."),
                "transactionLimit", integer("How many recent transactions to include.", 0, 100));
        return definition(
                "get_subscription",
                "Get subscription",
                "Return one subscription with its plan, entitlement periods, recent transactions and aggregated summary such as active periods and spend by currency.",
                "查询订阅详情",
                "查询单个订阅的套餐、权益周期、最近交易与汇总指标。",
                CATEGORY_QUERY,
                readOnly("Get subscription"),
                object(properties, List.of("name")),
                invocation -> {
                    var args = invocation.arguments();
                    var name = SubscriptionMcpArguments.requireText(args, "name");
                    var transactionLimit = SubscriptionMcpArguments.integer(args, "transactionLimit", 10);
                    return Mono.zip(
                                    queryService.getSubscription(name, transactionLimit),
                                    consoleService.getSubscriptionSummary(name))
                            .map(tuple -> {
                                var result = new LinkedHashMap<>(tuple.getT1());
                                result.put("summary", tuple.getT2());
                                return (Map<String, Object>) result;
                            });
                });
    }

    private McpToolDefinition listEntitlementPeriods() {
        var properties = Map.<String, Object>of(
                "subscriptionId", text("Optional subscription resource name."),
                "status", choice("Optional entitlement status.", PERIOD_STATUSES),
                "from", timestamp("Optional lower bound of the entitlement start date."),
                "to", timestamp("Optional upper bound of the entitlement start date."),
                "page", integer("Page number starting from 1.", 1, null),
                "size", integer("Page size between 1 and 200.", 1, 200));
        return definition(
                "list_entitlement_periods",
                "List entitlement periods",
                "List entitlement periods filtered by subscription, status and start date range. The effective status is derived from the current time.",
                "查询权益周期",
                "按订阅、状态与开始时间范围分页查询权益周期，并实时推导生效状态。",
                CATEGORY_PERIOD,
                readOnly("List entitlement periods"),
                object(properties, List.of()),
                invocation -> {
                    var args = invocation.arguments();
                    return queryService.listEntitlementPeriods(
                            SubscriptionMcpArguments.text(args, "subscriptionId"),
                            SubscriptionMcpArguments.text(args, "status"),
                            SubscriptionMcpArguments.timestamp(args, "from"),
                            SubscriptionMcpArguments.timestamp(args, "to"),
                            SubscriptionMcpArguments.integer(args, "page", 1),
                            SubscriptionMcpArguments.integer(args, "size", DEFAULT_PAGE_SIZE));
                });
    }

    private McpToolDefinition listTransactions() {
        var properties = Map.<String, Object>of(
                "subscriptionId", text("Optional subscription resource name."),
                "accountId", text("Optional account resource name."),
                "providerId", text("Optional provider resource name."),
                "currency", choice("Optional ISO 4217 currency code.", Currencies.codes()),
                "status", choice("Optional transaction status.", TRANSACTION_STATUSES),
                "from", timestamp("Optional lower bound of the transaction time."),
                "to", timestamp("Optional upper bound of the transaction time."),
                "page", integer("Page number starting from 1.", 1, null),
                "size", integer("Page size between 1 and 200.", 1, 200));
        return definition(
                "list_transactions",
                "List transactions",
                "List payment transactions filtered by subscription, account, provider, currency, status and transaction time range, newest first.",
                "查询交易记录",
                "按订阅、账户、供应商、币种、状态与交易时间范围分页查询交易记录。",
                CATEGORY_TRANSACTION,
                readOnly("List transactions"),
                object(properties, List.of()),
                invocation -> {
                    var args = invocation.arguments();
                    return queryService.listTransactions(
                            SubscriptionMcpArguments.text(args, "subscriptionId"),
                            SubscriptionMcpArguments.text(args, "accountId"),
                            SubscriptionMcpArguments.text(args, "providerId"),
                            SubscriptionMcpArguments.text(args, "currency"),
                            SubscriptionMcpArguments.text(args, "status"),
                            SubscriptionMcpArguments.timestamp(args, "from"),
                            SubscriptionMcpArguments.timestamp(args, "to"),
                            SubscriptionMcpArguments.integer(args, "page", 1),
                            SubscriptionMcpArguments.integer(args, "size", DEFAULT_PAGE_SIZE));
                });
    }

    private McpToolDefinition listUpcoming() {
        var properties = Map.<String, Object>of("days", integer("Days to look ahead, between 1 and 365.", 1, 365));
        return definition(
                "list_upcoming",
                "List upcoming renewals",
                "List upcoming renewals and expiries within the given number of days, sorted by date.",
                "查询即将到期",
                "查询指定天数内即将续费与到期的订阅事项。",
                CATEGORY_QUERY,
                readOnly("List upcoming renewals"),
                object(properties, List.of()),
                invocation -> {
                    var args = invocation.arguments();
                    var days = SubscriptionMcpArguments.integer(args, "days", 30);
                    return consoleService.getUpcoming(days).map(items -> {
                        var result = new LinkedHashMap<String, Object>();
                        result.put("days", days);
                        result.put("items", items);
                        return result;
                    });
                });
    }

    private McpToolDefinition getStatistics() {
        var properties = Map.<String, Object>of(
                "months", integer("Rolling window in months, between 1 and 60.", 1, 60),
                "currency",
                        choice(
                                "Optional currency to analyse; the largest currency is used when omitted.",
                                Currencies.codes()),
                "dimension", choice("Optional spend split dimension.", List.of("provider", "category", "plan")));
        return definition(
                "get_statistics",
                "Get spend statistics",
                "Return spend statistics for a rolling window of months, including currency totals, monthly trend, ranking, heatmap and aggregated counters.",
                "查询支出统计",
                "查询最近若干月的支出统计，包含币种汇总、月度趋势、排行、热力图与计数指标。",
                CATEGORY_QUERY,
                readOnly("Get spend statistics"),
                object(properties, List.of()),
                invocation -> {
                    var args = invocation.arguments();
                    var months = SubscriptionMcpArguments.integer(args, "months", 12);
                    return consoleService
                            .getStatistics(
                                    months,
                                    SubscriptionMcpArguments.text(args, "currency"),
                                    SubscriptionMcpArguments.text(args, "dimension"))
                            .map(statistics -> {
                                var result = new LinkedHashMap<String, Object>();
                                result.put("statistics", statistics);
                                return result;
                            });
                });
    }

    private McpToolDefinition listCatalog() {
        var properties = Map.<String, Object>of(
                "kind",
                        choice(
                                "Resource type to list.",
                                List.of(
                                        "Provider",
                                        "Account",
                                        "Plan",
                                        "Category",
                                        "Model",
                                        "BenefitType",
                                        "PaymentMethod",
                                        "Tag")),
                "keyword", text("Optional keyword matched against name and display fields."),
                "page", integer("Page number starting from 1.", 1, null),
                "size", integer("Page size between 1 and 200.", 1, 200));
        return definition(
                "list_catalog",
                "List configuration resources",
                "List configuration resources used by subscriptions: providers, accounts, plans, categories, models, benefit types, payment methods or tags.",
                "查询配置数据",
                "查询订阅依赖的配置资源，例如供应商、账户、套餐、分类、商业模式、权益类型、付款方式与标签。",
                CATEGORY_CATALOG,
                readOnly("List configuration resources"),
                object(properties, List.of("kind")),
                invocation -> {
                    var args = invocation.arguments();
                    return queryService.listCatalog(
                            SubscriptionMcpArguments.requireText(args, "kind"),
                            SubscriptionMcpArguments.text(args, "keyword"),
                            SubscriptionMcpArguments.integer(args, "page", 1),
                            SubscriptionMcpArguments.integer(args, "size", DEFAULT_PAGE_SIZE));
                });
    }

    private McpToolDefinition createSubscription() {
        var properties = Map.<String, Object>of(
                "providerId", text("Provider resource name. Use list_catalog with kind Provider to find it."),
                "accountId", text("Optional account resource name belonging to the provider."),
                "planId", text("Optional plan resource name belonging to the provider."),
                "iconImage", text("Optional icon image URL overriding the provider icon."),
                "priority", integer("Optional display priority; smaller values come first.", null, null));
        return definition(
                "create_subscription",
                "Create subscription",
                "Create a subscription record linking a provider, an optional account and an optional plan. Entitlement periods and payments are recorded separately.",
                "新建订阅",
                "新建订阅记录，仅关联供应商、账户与套餐模板。",
                CATEGORY_SUBSCRIPTION,
                write("Create subscription"),
                object(properties, List.of("providerId")),
                invocation -> commandService.createSubscription(invocation.arguments()));
    }

    private McpToolDefinition updateSubscription() {
        var properties = Map.<String, Object>of(
                "name", text("Subscription resource name."),
                "providerId", text("New provider resource name."),
                "accountId", text("New account resource name; send an empty string to clear the account."),
                "planId", text("New plan resource name; send an empty string to clear the plan."),
                "iconImage", text("New icon image URL; send an empty string to clear it."),
                "priority", integer("New display priority.", null, null));
        return definition(
                "update_subscription",
                "Update subscription",
                "Update the provider, account, plan, icon or priority of a subscription. Omitted fields are kept unchanged; empty strings clear optional references.",
                "更新订阅",
                "更新订阅的供应商、账户、套餐、图标或排序优先级，未提交的字段保持不变。",
                CATEGORY_SUBSCRIPTION,
                write("Update subscription"),
                object(properties, List.of("name")),
                invocation -> commandService.updateSubscription(invocation.arguments()));
    }

    private McpToolDefinition deleteSubscription() {
        var properties = Map.<String, Object>of(
                "name", text("Subscription resource name."),
                "cascade",
                        flag(
                                "When true, delete all entitlement periods of the subscription and their transactions first."));
        return definition(
                "delete_subscription",
                "Delete subscription",
                "Delete a subscription record. With cascade=true all its entitlement periods, their transactions and auto created membership subscriptions are deleted first.",
                "删除订阅",
                "删除订阅记录；开启级联删除时会先删除其权益周期、关联交易与自动生成的随附订阅。",
                CATEGORY_SUBSCRIPTION,
                destructive("Delete subscription"),
                object(properties, List.of("name")),
                invocation -> {
                    var args = invocation.arguments();
                    return commandService.deleteSubscription(
                            SubscriptionMcpArguments.requireText(args, "name"),
                            SubscriptionMcpArguments.flag(args, "cascade", false));
                });
    }

    private McpToolDefinition createEntitlementPeriod() {
        var properties = Map.<String, Object>ofEntries(
                Map.entry("subscriptionId", text("Subscription resource name.")),
                Map.entry("name", text("Optional entitlement period title.")),
                Map.entry("startDate", timestamp("Optional start date; defaults to the end of the latest period.")),
                Map.entry("endDate", timestamp("Optional end date; derived from the plan billing cycle when omitted.")),
                Map.entry(
                        "billingCycle", choice("Optional billing cycle used to derive the end date.", BILLING_CYCLES)),
                Map.entry("periodType", choice("Optional entitlement period type.", PERIOD_TYPES)),
                Map.entry("source", choice("Optional entitlement source.", PERIOD_SOURCES)),
                Map.entry("status", choice("Optional stored status.", PERIOD_STATUSES)),
                Map.entry("autoRenew", flag("Whether the entitlement renews automatically.")),
                Map.entry("nextBillingDate", timestamp("Optional predicted next billing date.")),
                Map.entry("membershipTier", text("Optional membership tier label.")),
                Map.entry("description", text("Optional notes about the entitlement period.")),
                Map.entry(
                        "transactionName",
                        text("Optional payment description; required fields create a charge record.")),
                Map.entry(
                        "originalAmount",
                        amount(
                                "Optional original amount. When provided, a completed charge transaction is created with the period.")),
                Map.entry("actualAmount", amount("Optional actually paid amount; defaults to originalAmount.")),
                Map.entry("currency", choice("Optional transaction currency.", Currencies.codes())),
                Map.entry("transactionTime", timestamp("Optional payment time; defaults to now.")),
                Map.entry("transactionType", choice("Optional transaction type.", TRANSACTION_TYPES)),
                Map.entry("priceType", choice("Optional price type.", PRICE_TYPES)),
                Map.entry("paymentMethod", text("Optional payment method id.")),
                Map.entry("paymentAccount", text("Optional payment account note.")),
                Map.entry("transactionDescription", text("Optional transaction notes.")));
        return definition(
                "create_entitlement_period",
                "Record entitlement period",
                "Record an entitlement period for a subscription, optionally together with its payment transaction. The end date comes from the plan billing cycle when omitted, and the start date continues after the latest period by default.",
                "记录权益周期",
                "为订阅记录一条权益周期，可同时记录本次扣费；结束时间默认为按套餐计费周期推导。",
                CATEGORY_PERIOD,
                write("Record entitlement period"),
                object(properties, List.of("subscriptionId")),
                invocation -> commandService.createEntitlementPeriod(invocation.arguments()));
    }

    private McpToolDefinition updateEntitlementPeriod() {
        var properties = Map.<String, Object>ofEntries(
                Map.entry("name", text("Entitlement period resource name.")),
                Map.entry("title", text("New entitlement period title.")),
                Map.entry("status", choice("New stored status.", PERIOD_STATUSES)),
                Map.entry("periodType", choice("New entitlement period type.", PERIOD_TYPES)),
                Map.entry("source", choice("New entitlement source.", PERIOD_SOURCES)),
                Map.entry("startDate", timestamp("New entitlement start date.")),
                Map.entry("endDate", timestamp("New entitlement end date.")),
                Map.entry("nextBillingDate", timestamp("New predicted next billing date.")),
                Map.entry("autoRenew", flag("Whether the entitlement renews automatically.")),
                Map.entry("membershipTier", text("New membership tier label.")),
                Map.entry("description", text("New notes.")),
                Map.entry("estimatedNextBillingAmount", amount("New estimated next billing amount.")),
                Map.entry(
                        "estimatedNextBillingCurrency",
                        choice("New estimated next billing currency.", Currencies.codes())));
        return definition(
                "update_entitlement_period",
                "Update entitlement period",
                "Update dates, status, renewal flags, estimated next billing or notes of an entitlement period. Omitted fields are kept unchanged.",
                "更新权益周期",
                "更新权益周期的有效期、状态、续费标记、预计扣费或备注。",
                CATEGORY_PERIOD,
                write("Update entitlement period"),
                object(properties, List.of("name")),
                invocation -> commandService.updateEntitlementPeriod(invocation.arguments()));
    }

    private McpToolDefinition deleteEntitlementPeriod() {
        var properties = Map.<String, Object>of("name", text("Entitlement period resource name."));
        return definition(
                "delete_entitlement_period",
                "Delete entitlement period",
                "Delete an entitlement period together with its transactions and included membership periods. Auto created subscriptions without remaining periods are removed.",
                "删除权益周期",
                "删除权益周期及其交易与随附会员周期；没有剩余周期的自动订阅会一并清理。",
                CATEGORY_PERIOD,
                destructive("Delete entitlement period"),
                object(properties, List.of("name")),
                invocation -> commandService.deleteEntitlementPeriod(
                        SubscriptionMcpArguments.requireText(invocation.arguments(), "name")));
    }

    private McpToolDefinition createTransaction() {
        var properties = Map.<String, Object>ofEntries(
                Map.entry("name", text("Transaction description shown in lists, for example the plan charge name.")),
                Map.entry("originalAmount", amount("Original amount before discount.")),
                Map.entry("subscriptionId", text("Optional subscription resource name.")),
                Map.entry("entitlementPeriodId", text("Optional entitlement period resource name.")),
                Map.entry("actualAmount", amount("Optional actually paid amount; defaults to originalAmount.")),
                Map.entry("currency", choice("Optional currency.", Currencies.codes())),
                Map.entry("transactionType", choice("Optional transaction type.", TRANSACTION_TYPES)),
                Map.entry("priceType", choice("Optional price type.", PRICE_TYPES)),
                Map.entry("status", choice("Optional transaction status.", TRANSACTION_STATUSES)),
                Map.entry("transactionTime", timestamp("Optional transaction time; defaults to now.")),
                Map.entry("paymentMethod", text("Optional payment method id.")),
                Map.entry("paymentAccount", text("Optional payment account note.")),
                Map.entry("description", text("Optional transaction notes.")),
                Map.entry("transactionReference", text("Optional payment reference or order number.")));
        return definition(
                "create_transaction",
                "Record transaction",
                "Record a payment transaction, optionally linked to a subscription and an entitlement period.",
                "记录交易",
                "记录一笔交易，可关联订阅与权益周期。",
                CATEGORY_TRANSACTION,
                write("Record transaction"),
                object(properties, List.of("name", "originalAmount")),
                invocation -> commandService.createTransaction(invocation.arguments()));
    }

    private McpToolDefinition deleteTransaction() {
        var properties = Map.<String, Object>of("name", text("Transaction resource name."));
        return definition(
                "delete_transaction",
                "Delete transaction",
                "Delete a single transaction record.",
                "删除交易",
                "删除单条交易记录。",
                CATEGORY_TRANSACTION,
                destructive("Delete transaction"),
                object(properties, List.of("name")),
                invocation -> commandService.deleteTransaction(
                        SubscriptionMcpArguments.requireText(invocation.arguments(), "name")));
    }

    private static McpToolDefinition definition(
            String name,
            String title,
            String description,
            String displayTitle,
            String displayDescription,
            String category,
            McpToolAnnotations annotations,
            Map<String, Object> inputSchema,
            Function<McpToolInvocation, Mono<Map<String, Object>>> action) {
        return McpToolDefinition.builder()
                .name(name)
                .title(title)
                .description(description)
                .displayTitle(displayTitle)
                .displayDescription(displayDescription)
                .category(category)
                .inputSchema(inputSchema)
                .annotations(annotations)
                .permission(invocation -> Mono.just(true))
                .handler(handler(action))
                .build();
    }

    private static McpToolHandler handler(Function<McpToolInvocation, Mono<Map<String, Object>>> action) {
        return invocation -> {
            try {
                return action.apply(invocation)
                        .map(result -> McpToolResult.success(result))
                        .onErrorResume(
                                SubscriptionMcpException.class,
                                error -> Mono.just(McpToolResult.error(error.code(), error.getMessage())));
            } catch (SubscriptionMcpException error) {
                return Mono.just(McpToolResult.error(error.code(), error.getMessage()));
            }
        };
    }

    private static McpToolAnnotations readOnly(String title) {
        return new McpToolAnnotations(true, false, true, false, title);
    }

    private static McpToolAnnotations write(String title) {
        return new McpToolAnnotations(false, false, false, false, title);
    }

    private static McpToolAnnotations destructive(String title) {
        return new McpToolAnnotations(false, true, false, false, title);
    }
}
