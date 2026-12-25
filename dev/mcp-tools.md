# MCP 工具文档

本文档介绍 plugin-subscriptions 通过 [Halo MCP Server](https://github.com/halo-dev/plugin-mcp-server) 向 AI 客户端贡献的订阅工具，包括启用方式、命名规则、参数与返回字段。

## 前置条件

| 条件 | 说明 |
| --- | --- |
| Halo | `>= 2.28.0` |
| MCP Server 插件 | `>= 1.3.0 & < 2.0.0`，需安装并启用 |
| 访问密钥 | 在「工具 → MCP 服务」创建，并勾选需要暴露的订阅工具 |

`plugin.yaml` 中 MCP Server 为可选依赖（`mcp-server?`），未安装时本插件仍可独立启用，只是不会出现在 MCP 工具目录中。

## 启用与授权

1. 在 Halo 控制台安装并启用 MCP Server 插件。
2. 打开「工具 → MCP 服务」，创建访问密钥。
3. 在密钥的工具选择器中按「订阅记录 → 分类」勾选工具，保存后复制客户端配置。
4. 通过 `https://<站点域名>/mcp` 连接，协议描述可交给客户端自动读取。

访问密钥的工具白名单在插件权限回调之前校验，本插件的授权回调恒返回 `true`，因此工具的可调用范围完全由访问密钥决定。新贡献的工具不会自动加入已有密钥，管理员需要在「MCP 服务」中手动勾选。

## 工具命名与分类

Provider 只声明插件内唯一的 snake_case 本地名称，MCP Server 会按所属插件生成全局协议名称：

```text
<插件 ID>__<本地名称>
plugin-subscriptions__list_subscriptions
```

`category` 只影响管理界面与访问密钥工具选择器的分组，不改变协议名、输入输出 Schema 或授权粒度。本插件提供五个分类：

| 分类 | 包含的工具 |
| --- | --- |
| 订阅查询 | `list_subscriptions`、`get_subscription`、`list_upcoming`、`get_statistics` |
| 订阅管理 | `create_subscription`、`update_subscription`、`delete_subscription` |
| 权益周期 | `list_entitlement_periods`、`create_entitlement_period`、`update_entitlement_period`、`delete_entitlement_period` |
| 交易记录 | `list_transactions`、`create_transaction`、`delete_transaction` |
| 配置数据 | `list_catalog` |

## 通用约定

- **分页**：`page` 从 `1` 开始，`size` 取值范围 `1～200`，默认 `20`。分页响应统一为 `{ page, size, total, items }`。
- **时间入参**：接受带偏移的 ISO-8601（`2026-01-31T10:00:00+08:00`）、不带时区的本地时间（`2026-01-31T10:00:00`）与纯日期（`2026-01-31`）。后两种按服务器默认时区解释。
- **时间出参**：统一换算为服务器本地时区的 ISO-8601 字符串。
- **金额**：`number` 类型，不能为负数；币种使用 ISO 4217 代码，服务端统一转为大写。不同币种分别汇总，不做汇率换算。
- **枚举**：`periodType`、`source`、`status`、`transactionType`、`priceType` 等字段在输入 Schema 中以 `enum` 声明，服务端会再次校验。
- **错误**：预期内失败通过 `McpToolResult.error(code, message)` 返回，`code` 稳定可判断：

| 错误码 | 含义 |
| --- | --- |
| `INVALID_ARGUMENT` | 参数缺失、越界、枚举不合法、关联资源不匹配 |
| `NOT_FOUND` | 订阅、权益周期、交易、供应商、账户或套餐不存在 |
| `CONFLICT` | 唯一性冲突，例如同一账户下重复使用套餐模板 |

错误结果示例（调用 `get_subscription` 时传入不存在的名称）：

```json
{
  "isError": true,
  "content": [
    {
      "type": "text",
      "text": "NOT_FOUND: Subscription subscription-7c1e not found"
    }
  ],
  "structuredContent": {
    "error": {
      "code": "NOT_FOUND",
      "message": "Subscription subscription-7c1e not found"
    }
  }
}
```

成功结果的载荷在 MCP 协议中对应 `structuredContent` 字段，下文各工具的「返回示例」即该字段的内容。

## 工具清单

| 分类 | 本地名称 | 协议名称 | 说明 | 提示 |
| --- | --- | --- | --- | --- |
| 订阅查询 | `list_subscriptions` | `plugin-subscriptions__list_subscriptions` | 分页查询订阅 | `readOnly` |
| 订阅查询 | `get_subscription` | `plugin-subscriptions__get_subscription` | 查询订阅详情与汇总 | `readOnly` |
| 订阅查询 | `list_upcoming` | `plugin-subscriptions__list_upcoming` | 查询即将续费与到期 | `readOnly` |
| 订阅查询 | `get_statistics` | `plugin-subscriptions__get_statistics` | 查询支出统计 | `readOnly` |
| 配置数据 | `list_catalog` | `plugin-subscriptions__list_catalog` | 查询配置资源 | `readOnly` |
| 订阅管理 | `create_subscription` | `plugin-subscriptions__create_subscription` | 新建订阅 | 写入 |
| 订阅管理 | `update_subscription` | `plugin-subscriptions__update_subscription` | 更新订阅 | 写入 |
| 订阅管理 | `delete_subscription` | `plugin-subscriptions__delete_subscription` | 删除订阅 | `destructive` |
| 权益周期 | `list_entitlement_periods` | `plugin-subscriptions__list_entitlement_periods` | 分页查询权益周期 | `readOnly` |
| 权益周期 | `create_entitlement_period` | `plugin-subscriptions__create_entitlement_period` | 记录权益周期（可同时扣费） | 写入 |
| 权益周期 | `update_entitlement_period` | `plugin-subscriptions__update_entitlement_period` | 更新权益周期 | 写入 |
| 权益周期 | `delete_entitlement_period` | `plugin-subscriptions__delete_entitlement_period` | 级联删除权益周期 | `destructive` |
| 交易记录 | `list_transactions` | `plugin-subscriptions__list_transactions` | 分页查询交易 | `readOnly` |
| 交易记录 | `create_transaction` | `plugin-subscriptions__create_transaction` | 记录交易 | 写入 |
| 交易记录 | `delete_transaction` | `plugin-subscriptions__delete_transaction` | 删除交易 | `destructive` |

## 查询工具

### list_subscriptions

分页查询订阅记录，附带当前权益周期与解析后的供应商、账户、套餐名称。按 `priority` 升序、创建时间倒序排列。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `keyword` | string | 否 | 匹配订阅名称、供应商名称、账户名称与套餐名称 |
| `providerId` | string | 否 | 供应商资源名称 |
| `accountId` | string | 否 | 账户资源名称 |
| `page` | integer | 否 | 页码，从 `1` 开始，默认 `1` |
| `size` | integer | 否 | 每页数量，`1～200`，默认 `20` |

返回 `{ page, size, total, items }`，`items` 为订阅视图，见[订阅视图](#订阅视图)。

返回示例：

```json
{
  "page": 1,
  "size": 20,
  "total": 1,
  "items": [
    {
      "name": "subscription-7c1e",
      "providerId": "provider-8f2c",
      "providerName": "Netflix",
      "accountId": "account-31ad",
      "accountName": "家庭账户",
      "planId": "plan-9b47",
      "planName": "高级会员",
      "iconImage": "https://cdn.example.com/netflix.png",
      "priority": 10,
      "autoCreated": false,
      "currency": "CNY",
      "renewalType": "auto_renew",
      "paymentType": "alipay",
      "category": "流媒体",
      "model": "个人订阅",
      "tags": ["娱乐"],
      "createdAt": "2026-01-05T09:30:00+08:00",
      "entitlement": {
        "name": "entitlement-period-5d92",
        "title": "高级会员 权益",
        "subscriptionId": "subscription-7c1e",
        "parentPeriodId": null,
        "transactionId": "transaction-a1b2",
        "accountId": "account-31ad",
        "providerId": "provider-8f2c",
        "planId": "plan-9b47",
        "planName": "高级会员",
        "periodType": "regular",
        "status": "active",
        "effectiveStatus": "active",
        "source": "purchase",
        "autoRenew": true,
        "included": false,
        "startDate": "2026-01-05T00:00:00+08:00",
        "endDate": "2026-02-05T00:00:00+08:00",
        "nextBillingDate": "2026-02-05T00:00:00+08:00",
        "estimatedNextBillingAmount": 68.0,
        "estimatedNextBillingCurrency": "CNY",
        "membershipTier": null,
        "description": null,
        "createdAt": "2026-01-05T09:30:00+08:00"
      }
    }
  ]
}
```

### get_subscription

返回单个订阅的套餐、全部权益周期、最近交易与汇总指标。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `name` | string | 是 | 订阅资源名称 |
| `transactionLimit` | integer | 否 | 返回的最近交易数量，`0～100`，默认 `10`；`0` 表示不返回交易 |

返回订阅视图，并额外包含：

| 字段 | 说明 |
| --- | --- |
| `plan` | 套餐视图，见[配置资源视图](#配置资源视图) |
| `periods` | 全部权益周期视图，按开始时间倒序 |
| `transactions` | 最近交易视图，按交易时间倒序 |
| `summary` | 订阅汇总，见[订阅汇总](#订阅汇总) |

订阅不存在（或已删除）返回 `NOT_FOUND`。

返回示例：

```json
{
  "name": "subscription-7c1e",
  "providerId": "provider-8f2c",
  "providerName": "Netflix",
  "accountId": "account-31ad",
  "accountName": "家庭账户",
  "planId": "plan-9b47",
  "planName": "高级会员",
  "iconImage": "https://cdn.example.com/netflix.png",
  "priority": 10,
  "autoCreated": false,
  "currency": "CNY",
  "renewalType": "auto_renew",
  "paymentType": "alipay",
  "category": "流媒体",
  "model": "个人订阅",
  "tags": ["娱乐"],
  "createdAt": "2026-01-05T09:30:00+08:00",
  "entitlement": {
    "name": "entitlement-period-5d92",
    "title": "高级会员 权益",
    "subscriptionId": "subscription-7c1e",
    "parentPeriodId": null,
    "transactionId": "transaction-a1b2",
    "accountId": "account-31ad",
    "providerId": "provider-8f2c",
    "planId": "plan-9b47",
    "planName": "高级会员",
    "periodType": "regular",
    "status": "active",
    "effectiveStatus": "active",
    "source": "purchase",
    "autoRenew": true,
    "included": false,
    "startDate": "2026-01-05T00:00:00+08:00",
    "endDate": "2026-02-05T00:00:00+08:00",
    "nextBillingDate": "2026-02-05T00:00:00+08:00",
    "estimatedNextBillingAmount": 68.0,
    "estimatedNextBillingCurrency": "CNY",
    "membershipTier": null,
    "description": null,
    "createdAt": "2026-01-05T09:30:00+08:00"
  },
  "plan": {
    "planId": "plan-9b47",
    "planName": "高级会员",
    "providerId": "provider-8f2c",
    "categoryId": "streaming",
    "modelId": "personal",
    "description": "4K 超高清，4 台设备同时观看",
    "currency": "CNY",
    "renewalType": "auto_renew",
    "paymentType": "alipay",
    "membershipTier": false,
    "tierOrder": null,
    "active": true,
    "benefitTypes": ["benefit-4k", "benefit-multi-device"],
    "tags": ["tag-entertainment"],
    "includedPlanIds": [],
    "effectiveStartDate": "2026-01-01",
    "effectiveEndDate": null,
    "prices": [
      {
        "billingCycle": "monthly",
        "customInterval": null,
        "customIntervalUnit": null,
        "standardPrice": 68.0
      }
    ]
  },
  "periods": [
    {
      "name": "entitlement-period-5d92",
      "title": "高级会员 权益",
      "subscriptionId": "subscription-7c1e",
      "parentPeriodId": null,
      "transactionId": "transaction-a1b2",
      "accountId": "account-31ad",
      "providerId": "provider-8f2c",
      "planId": "plan-9b47",
      "planName": "高级会员",
      "periodType": "regular",
      "status": "active",
      "effectiveStatus": "active",
      "source": "purchase",
      "autoRenew": true,
      "included": false,
      "startDate": "2026-01-05T00:00:00+08:00",
      "endDate": "2026-02-05T00:00:00+08:00",
      "nextBillingDate": "2026-02-05T00:00:00+08:00",
      "estimatedNextBillingAmount": 68.0,
      "estimatedNextBillingCurrency": "CNY",
      "membershipTier": null,
      "description": null,
      "createdAt": "2026-01-05T09:30:00+08:00"
    }
  ],
  "transactions": [
    {
      "name": "transaction-a1b2",
      "title": "高级会员月费",
      "subscriptionId": "subscription-7c1e",
      "accountId": "account-31ad",
      "providerId": "provider-8f2c",
      "entitlementPeriodId": "entitlement-period-5d92",
      "transactionType": "charge",
      "priceType": "standard",
      "status": "completed",
      "originalAmount": 68.0,
      "actualAmount": 68.0,
      "discountAmount": null,
      "currency": "CNY",
      "discountDescription": null,
      "transactionTime": "2026-01-05T09:31:00+08:00",
      "entitlementStart": "2026-01-05T00:00:00+08:00",
      "entitlementEnd": "2026-02-05T00:00:00+08:00",
      "durationType": "billing_cycle",
      "fixedDays": null,
      "paymentMethod": "alipay",
      "paymentAccount": "family@example.com",
      "transactionReference": "202601050001",
      "externalTransactionId": null,
      "description": null,
      "createdAt": "2026-01-05T09:31:00+08:00"
    }
  ],
  "summary": {
    "activePeriodCount": 1,
    "periodCount": 3,
    "upcomingCount": 1,
    "renewalCount": 1,
    "expiryCount": 0,
    "transactionCount": 3,
    "spendGroups": [
      {
        "currency": "CNY",
        "total": 204.0,
        "currentMonth": 68.0,
        "monthlyAverage": 68.0,
        "transactionCount": 3
      }
    ]
  }
}
```

### list_upcoming

查询指定天数内即将续费与到期的权益周期，按日期升序。只统计顶层权益周期，随附周期、已过期与已撤销的周期不会出现在结果中。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `days` | integer | 否 | 预览天数，`1～365`，默认 `30` |

返回 `{ days, items }`，`items` 元素字段：

| 字段 | 说明 |
| --- | --- |
| `key` | `<权益周期名称>-<kind>` |
| `periodName` | 权益周期标题 |
| `subscriptionId` / `subscriptionName` | 关联订阅；`subscriptionName` 当前取订阅关联的套餐资源名称 |
| `planId` | 套餐资源名称 |
| `kind` | `renewal`（续费）或 `expiry`（到期） |
| `date` / `timestamp` | 事项时间与毫秒时间戳 |
| `daysLeft` | 剩余天数 |
| `amount` / `currency` | 预计扣费金额与币种，仅续费事项有值 |
| `providerId` / `providerName` | 供应商 |
| `accountId` / `accountName` | 账户 |

返回示例：

```json
{
  "days": 30,
  "items": [
    {
      "key": "entitlement-period-5d92-renewal",
      "periodName": "高级会员 权益",
      "subscriptionId": "subscription-7c1e",
      "subscriptionName": "plan-9b47",
      "planId": "plan-9b47",
      "kind": "renewal",
      "date": "2026-02-05T00:00:00+08:00",
      "timestamp": 1770163200000,
      "daysLeft": 12,
      "amount": 68.0,
      "currency": "CNY",
      "providerId": "provider-8f2c",
      "providerName": "Netflix",
      "accountId": "account-31ad",
      "accountName": "家庭账户"
    },
    {
      "key": "entitlement-period-5d92-expiry",
      "periodName": "高级会员 权益",
      "subscriptionId": "subscription-7c1e",
      "subscriptionName": "plan-9b47",
      "planId": "plan-9b47",
      "kind": "expiry",
      "date": "2026-02-05T00:00:00+08:00",
      "timestamp": 1770163200000,
      "daysLeft": 12,
      "amount": null,
      "currency": null,
      "providerId": "provider-8f2c",
      "providerName": "Netflix",
      "accountId": "account-31ad",
      "accountName": "家庭账户"
    }
  ]
}
```

### get_statistics

按滚动窗口统计支出，包含币种汇总、月度趋势、排行、热力图与计数指标。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `months` | integer | 否 | 统计窗口月数，`1～60`，默认 `12` |
| `currency` | string | 否 | 指定分析币种；省略时使用实付金额最大的币种 |
| `dimension` | string | 否 | 趋势拆分的维度：`provider`、`category`、`plan` |

返回 `{ statistics }`，`statistics` 字段：

| 字段 | 说明 |
| --- | --- |
| `currencySpends` | 按币种汇总：`currency`、`total`、`currentMonth`、`monthlyAverage`、`transactionCount` |
| `activeCurrency` | 当前分析币种 |
| `trend` | 月度趋势：`key`、`label`、`total`、`transactionCount`、`segments`（`key`、`label`、`amount`、`transactionCount`） |
| `rank` | 支出排行：`key`、`label`、`amount`、`transactionCount`、`share`、`other` |
| `heatmap` | 热力图数据 |
| `subscriptionTotal` / `providerTotal` / `periodTotal` | 订阅、供应商、权益周期总数 |
| `activeEntitlements` | 当前生效的权益周期数量 |
| `renewalCount` / `expiryCount` | 窗口内续费与到期事项数量 |
| `upcoming` | 即将到期事项，字段同 `list_upcoming` 的 `items` |
| `subscriptionNames` | 订阅标识映射，值为订阅关联的套餐资源名称 |

返回示例：

```json
{
  "statistics": {
    "currencySpends": [
      {
        "currency": "CNY",
        "total": 204.0,
        "currentMonth": 68.0,
        "monthlyAverage": 68.0,
        "transactionCount": 3
      }
    ],
    "activeCurrency": "CNY",
    "trend": [
      {
        "key": "2026-01",
        "label": "2026-01",
        "total": 68.0,
        "transactionCount": 1,
        "segments": [
          {
            "key": "provider-8f2c",
            "label": "Netflix",
            "amount": 68.0,
            "transactionCount": 1
          }
        ]
      }
    ],
    "rank": [
      {
        "key": "provider-8f2c",
        "label": "Netflix",
        "amount": 204.0,
        "transactionCount": 3,
        "share": 1.0,
        "other": false
      }
    ],
    "heatmap": {
      "cells": [
        {
          "date": "2026-01-05",
          "week": 1,
          "weekday": 1,
          "amount": 68.0,
          "transactionCount": 1,
          "level": 4,
          "future": false
        }
      ],
      "monthLabels": [{ "week": 0, "label": "1月" }],
      "maxAmount": 68.0,
      "weeks": 53
    },
    "subscriptionTotal": 1,
    "providerTotal": 1,
    "activeEntitlements": 1,
    "periodTotal": 3,
    "upcoming": [
      {
        "key": "entitlement-period-5d92-renewal",
        "periodName": "高级会员 权益",
        "subscriptionId": "subscription-7c1e",
        "subscriptionName": "plan-9b47",
        "planId": "plan-9b47",
        "kind": "renewal",
        "date": "2026-02-05T00:00:00+08:00",
        "timestamp": 1770163200000,
        "daysLeft": 12,
        "amount": 68.0,
        "currency": "CNY",
        "providerId": "provider-8f2c",
        "providerName": "Netflix",
        "accountId": "account-31ad",
        "accountName": "家庭账户"
      }
    ],
    "renewalCount": 1,
    "expiryCount": 0,
    "subscriptionNames": {
      "subscription-7c1e": "plan-9b47"
    }
  }
}
```

### list_catalog

查询订阅依赖的配置资源。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `kind` | string | 是 | `Provider`、`Account`、`Plan`、`Category`、`Model`、`BenefitType`、`PaymentMethod`、`Tag`；大小写与复数形式均可识别 |
| `keyword` | string | 否 | 匹配名称、标题、标识、描述、供应商与套餐字段 |
| `page` | integer | 否 | 页码，默认 `1` |
| `size` | integer | 否 | 每页数量，`1～200`，默认 `20` |

返回 `{ page, size, total, items }`，`items` 为对应资源的视图，见[配置资源视图](#配置资源视图)。`kind` 不受支持时返回 `INVALID_ARGUMENT`。

返回示例（`kind: "Provider"`）：

```json
{
  "page": 1,
  "size": 20,
  "total": 1,
  "items": [
    {
      "name": "provider-8f2c",
      "displayName": "Netflix",
      "website": "https://www.netflix.com",
      "iconImage": "https://cdn.example.com/netflix.png",
      "description": "流媒体订阅服务"
    }
  ]
}
```

返回示例（`kind: "Account"`）：

```json
{
  "page": 1,
  "size": 20,
  "total": 1,
  "items": [
    {
      "name": "account-31ad",
      "title": "家庭账户",
      "providerId": "provider-8f2c",
      "accountIdentifier": "family@example.com",
      "avatarImage": null,
      "profileUrl": null,
      "description": null,
      "defaultPaymentMethod": "alipay",
      "defaultPaymentAccount": "family@example.com",
      "defaultCurrency": "CNY",
      "tags": ["tag-family"]
    }
  ]
}
```

## 订阅管理

### create_subscription

新建订阅记录，只保存供应商、账户与套餐的关联关系；有效期与扣费通过权益周期、交易记录单独维护。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `providerId` | string | 是 | 供应商资源名称 |
| `accountId` | string | 否 | 该供应商下的账户资源名称 |
| `planId` | string | 否 | 该供应商下的套餐资源名称 |
| `iconImage` | string | 否 | 覆盖供应商图标的图片地址 |
| `priority` | integer | 否 | 展示排序，数值越小越靠前 |

账户或套餐不属于指定供应商时返回 `INVALID_ARGUMENT`；资源不存在返回 `NOT_FOUND`。

返回 `{ created: true, subscription }`，`subscription` 为订阅视图。新建时还没有权益周期，`entitlement` 为 `null`。

返回示例：

```json
{
  "created": true,
  "subscription": {
    "name": "subscription-7c1e",
    "providerId": "provider-8f2c",
    "providerName": "Netflix",
    "accountId": "account-31ad",
    "accountName": "家庭账户",
    "planId": "plan-9b47",
    "planName": "高级会员",
    "iconImage": null,
    "priority": 10,
    "autoCreated": false,
    "currency": "CNY",
    "renewalType": "auto_renew",
    "paymentType": "alipay",
    "category": "流媒体",
    "model": "个人订阅",
    "tags": ["娱乐"],
    "createdAt": "2026-01-05T09:30:00+08:00",
    "entitlement": null
  }
}
```

### update_subscription

更新订阅的关联关系、图标或排序优先级。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `name` | string | 是 | 订阅资源名称 |
| `providerId` | string | 否 | 新的供应商资源名称 |
| `accountId` | string | 否 | 新的账户资源名称；传空字符串表示清空 |
| `planId` | string | 否 | 新的套餐资源名称；传空字符串表示清空 |
| `iconImage` | string | 否 | 新的图标地址；传空字符串表示清空 |
| `priority` | integer | 否 | 新的排序优先级 |

未提交的字段保持不变；上述可写字段全部缺省时返回 `INVALID_ARGUMENT`。更换 `providerId` 时，如果现有账户属于其他供应商，需要同时提交新的 `accountId`。

返回 `{ updated: true, subscription }`。

返回示例：

```json
{
  "updated": true,
  "subscription": {
    "name": "subscription-7c1e",
    "providerId": "provider-8f2c",
    "providerName": "Netflix",
    "accountId": null,
    "accountName": null,
    "planId": "plan-9b47",
    "planName": "高级会员",
    "iconImage": "https://cdn.example.com/netflix.png",
    "priority": 5,
    "autoCreated": false,
    "currency": "CNY",
    "renewalType": "auto_renew",
    "paymentType": "alipay",
    "category": "流媒体",
    "model": "个人订阅",
    "tags": ["娱乐"],
    "createdAt": "2026-01-05T09:30:00+08:00",
    "entitlement": {
      "name": "entitlement-period-5d92",
      "title": "高级会员 权益",
      "subscriptionId": "subscription-7c1e",
      "parentPeriodId": null,
      "transactionId": "transaction-a1b2",
      "accountId": "account-31ad",
      "providerId": "provider-8f2c",
      "planId": "plan-9b47",
      "planName": "高级会员",
      "periodType": "regular",
      "status": "active",
      "effectiveStatus": "active",
      "source": "purchase",
      "autoRenew": true,
      "included": false,
      "startDate": "2026-01-05T00:00:00+08:00",
      "endDate": "2026-02-05T00:00:00+08:00",
      "nextBillingDate": "2026-02-05T00:00:00+08:00",
      "estimatedNextBillingAmount": 68.0,
      "estimatedNextBillingCurrency": "CNY",
      "membershipTier": null,
      "description": null,
      "createdAt": "2026-01-05T09:30:00+08:00"
    }
  }
}
```

### delete_subscription

删除订阅记录。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `name` | string | 是 | 订阅资源名称 |
| `cascade` | boolean | 否 | 为 `true` 时先级联删除其权益周期、关联交易与自动生成的随附订阅，默认 `false` |

返回 `{ deleted: true, cascade, subscription }`；`cascade=true` 时额外返回 `deletedPeriods`、`deletedTransactions`、`deletedSubscriptions` 计数。

返回示例（`cascade=false`）：

```json
{
  "deleted": true,
  "cascade": false,
  "subscription": "subscription-7c1e"
}
```

返回示例（`cascade=true`）：

```json
{
  "deleted": true,
  "cascade": true,
  "subscription": "subscription-7c1e",
  "deletedPeriods": 3,
  "deletedTransactions": 3,
  "deletedSubscriptions": 1
}
```

## 权益周期

### list_entitlement_periods

按订阅、状态与开始时间范围分页查询权益周期，按开始时间倒序。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `subscriptionId` | string | 否 | 订阅资源名称 |
| `status` | string | 否 | 存储状态：`pending`、`active`、`expired`、`revoked`、`paused` |
| `from` | string | 否 | 开始时间下限（按权益开始时间过滤） |
| `to` | string | 否 | 开始时间上限（按权益开始时间过滤） |
| `page` | integer | 否 | 页码，默认 `1` |
| `size` | integer | 否 | 每页数量，`1～200`，默认 `20` |

`status` 过滤的是存储值；返回结果中的 `effectiveStatus` 会按当前时间实时推导。返回 `{ page, size, total, items }`，见[权益周期视图](#权益周期视图)。

返回示例：

```json
{
  "page": 1,
  "size": 20,
  "total": 2,
  "items": [
    {
      "name": "entitlement-period-5d92",
      "title": "高级会员 权益",
      "subscriptionId": "subscription-7c1e",
      "parentPeriodId": null,
      "transactionId": "transaction-a1b2",
      "accountId": "account-31ad",
      "providerId": "provider-8f2c",
      "planId": "plan-9b47",
      "planName": "高级会员",
      "periodType": "regular",
      "status": "active",
      "effectiveStatus": "active",
      "source": "purchase",
      "autoRenew": true,
      "included": false,
      "startDate": "2026-01-05T00:00:00+08:00",
      "endDate": "2026-02-05T00:00:00+08:00",
      "nextBillingDate": "2026-02-05T00:00:00+08:00",
      "estimatedNextBillingAmount": 68.0,
      "estimatedNextBillingCurrency": "CNY",
      "membershipTier": null,
      "description": null,
      "createdAt": "2026-01-05T09:30:00+08:00"
    },
    {
      "name": "entitlement-period-2f81",
      "title": "新用户首月体验",
      "subscriptionId": "subscription-7c1e",
      "parentPeriodId": null,
      "transactionId": "transaction-b7c3",
      "accountId": "account-31ad",
      "providerId": "provider-8f2c",
      "planId": "plan-9b47",
      "planName": "高级会员",
      "periodType": "promotional",
      "status": "expired",
      "effectiveStatus": "expired",
      "source": "promotion",
      "autoRenew": false,
      "included": false,
      "startDate": "2025-12-01T00:00:00+08:00",
      "endDate": "2025-12-31T00:00:00+08:00",
      "nextBillingDate": null,
      "estimatedNextBillingAmount": null,
      "estimatedNextBillingCurrency": null,
      "membershipTier": "体验会员",
      "description": "首月体验价 9.9 元",
      "createdAt": "2025-12-01T10:12:00+08:00"
    }
  ]
}
```

### create_entitlement_period

为订阅记录一条权益周期，可同时记录本次扣费。结束时间缺省时按套餐计费周期推导；开始时间缺省时接续上一条周期的结束时间，若已过期则取当前时间。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `subscriptionId` | string | 是 | 订阅资源名称 |
| `name` | string | 否 | 权益周期标题，最长 `100` 字符；默认 `<套餐名称> 权益` |
| `startDate` | string | 否 | 开始时间，默认接续上一条周期 |
| `endDate` | string | 否 | 结束时间，缺省时按套餐计费周期推导 |
| `billingCycle` | string | 否 | 指定计费周期以推导结束时间：`daily`、`weekly`、`monthly`、`quarterly`、`semi_annual`、`yearly`、`custom`、`one_time`、`usage_based` |
| `periodType` | string | 否 | 周期类型：`trial`、`promotional`、`regular`、`extension`、`manual_adjustment`、`gift`、`compensation`，默认 `regular` |
| `source` | string | 否 | 来源：`purchase`、`trial_signup`、`auto_renewal`、`manual_renewal`、`gift`、`promotion`、`manual_adjustment`、`compensation`、`refund`，默认 `purchase` |
| `status` | string | 否 | 存储状态，默认 `active` |
| `autoRenew` | boolean | 否 | 是否自动续费，默认 `false` |
| `nextBillingDate` | string | 否 | 预计下次扣费时间 |
| `membershipTier` | string | 否 | 会员等级标签，最长 `64` 字符 |
| `description` | string | 否 | 备注，最长 `1000` 字符 |
| `transactionName` | string | 否 | 扣费名称，最长 `100` 字符；默认「订阅扣费」 |
| `originalAmount` | number | 否 | 原价；提供后会同时创建一条 `completed` 的扣费交易 |
| `actualAmount` | number | 否 | 实付金额，默认等于 `originalAmount` |
| `currency` | string | 否 | 交易币种，默认取套餐币种 |
| `transactionTime` | string | 否 | 扣费时间，默认当前时间 |
| `transactionType` | string | 否 | 交易类型，默认 `charge` |
| `priceType` | string | 否 | 价格类型：`standard`、`promotional`、`discounted`、`trial`、`free`、`custom`，默认 `standard` |
| `paymentMethod` | string | 否 | 付款方式标识 |
| `paymentAccount` | string | 否 | 付款账户备注 |
| `transactionDescription` | string | 否 | 交易备注，最长 `1000` 字符 |

行为说明：

- 无法推导结束时间（套餐缺少价格、`billingCycle` 与套餐价格不匹配）时返回 `INVALID_ARGUMENT`，此时必须显式提供 `endDate`。
- `endDate` 必须晚于 `startDate`。
- 同一账户下套餐模板已被其他订阅使用时返回 `CONFLICT`。
- 交易流水类型固定为 `billing_cycle`，并写入权益起止时间。

返回 `{ created: true, period, transaction }`；未提供 `originalAmount` 时 `transaction` 为 `null`。

返回示例：

```json
{
  "created": true,
  "period": {
    "name": "entitlement-period-5d92",
    "title": "高级会员 权益",
    "subscriptionId": "subscription-7c1e",
    "parentPeriodId": null,
    "transactionId": "transaction-a1b2",
    "accountId": "account-31ad",
    "providerId": "provider-8f2c",
    "planId": "plan-9b47",
    "planName": "高级会员",
    "periodType": "regular",
    "status": "active",
    "effectiveStatus": "active",
    "source": "purchase",
    "autoRenew": true,
    "included": false,
    "startDate": "2026-01-05T00:00:00+08:00",
    "endDate": "2026-02-05T00:00:00+08:00",
    "nextBillingDate": "2026-02-05T00:00:00+08:00",
    "estimatedNextBillingAmount": null,
    "estimatedNextBillingCurrency": null,
    "membershipTier": null,
    "description": null,
    "createdAt": "2026-01-05T09:30:00+08:00"
  },
  "transaction": {
    "name": "transaction-a1b2",
    "title": "高级会员月费",
    "subscriptionId": "subscription-7c1e",
    "accountId": "account-31ad",
    "providerId": "provider-8f2c",
    "entitlementPeriodId": "entitlement-period-5d92",
    "transactionType": "charge",
    "priceType": "standard",
    "status": "completed",
    "originalAmount": 68.0,
    "actualAmount": 68.0,
    "discountAmount": null,
    "currency": "CNY",
    "discountDescription": null,
    "transactionTime": "2026-01-05T09:30:00+08:00",
    "entitlementStart": "2026-01-05T00:00:00+08:00",
    "entitlementEnd": "2026-02-05T00:00:00+08:00",
    "durationType": "billing_cycle",
    "fixedDays": null,
    "paymentMethod": null,
    "paymentAccount": null,
    "transactionReference": null,
    "externalTransactionId": null,
    "description": null,
    "createdAt": "2026-01-05T09:30:00+08:00"
  }
}
```

### update_entitlement_period

更新权益周期的有效期、状态、续费标记、预计扣费或备注。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `name` | string | 是 | 权益周期资源名称 |
| `title` | string | 否 | 新标题，最长 `100` 字符，提供时不能为空 |
| `status` | string | 否 | 新存储状态 |
| `periodType` | string | 否 | 新周期类型 |
| `source` | string | 否 | 新来源 |
| `startDate` | string | 否 | 新开始时间 |
| `endDate` | string | 否 | 新结束时间 |
| `nextBillingDate` | string | 否 | 新预计扣费时间 |
| `autoRenew` | boolean | 否 | 是否自动续费 |
| `membershipTier` | string | 否 | 新会员等级标签 |
| `description` | string | 否 | 新备注 |
| `estimatedNextBillingAmount` | number | 否 | 新的预计扣费金额 |
| `estimatedNextBillingCurrency` | string | 否 | 新的预计扣费币种 |

未提交的字段保持不变；除 `name` 外全部缺省时返回 `INVALID_ARGUMENT`；更新后 `endDate` 必须晚于 `startDate`。返回 `{ updated: true, period }`。

返回示例：

```json
{
  "updated": true,
  "period": {
    "name": "entitlement-period-5d92",
    "title": "高级会员 权益（年付）",
    "subscriptionId": "subscription-7c1e",
    "parentPeriodId": null,
    "transactionId": "transaction-a1b2",
    "accountId": "account-31ad",
    "providerId": "provider-8f2c",
    "planId": "plan-9b47",
    "planName": "高级会员",
    "periodType": "regular",
    "status": "active",
    "effectiveStatus": "active",
    "source": "purchase",
    "autoRenew": true,
    "included": false,
    "startDate": "2026-01-05T00:00:00+08:00",
    "endDate": "2027-01-05T00:00:00+08:00",
    "nextBillingDate": "2027-01-05T00:00:00+08:00",
    "estimatedNextBillingAmount": 688.0,
    "estimatedNextBillingCurrency": "CNY",
    "membershipTier": null,
    "description": "改为年付方案",
    "createdAt": "2026-01-05T09:30:00+08:00"
  }
}
```

### delete_entitlement_period

级联删除权益周期，同时删除其交易与随附会员周期；没有剩余周期的自动生成订阅会一并清理。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `name` | string | 是 | 权益周期资源名称 |

返回 `{ deleted: true, deletedPeriods, deletedTransactions, deletedSubscriptions }`。

返回示例：

```json
{
  "deleted": true,
  "deletedPeriods": 1,
  "deletedTransactions": 1,
  "deletedSubscriptions": 1
}
```

## 交易记录

### list_transactions

按订阅、账户、供应商、币种、状态与交易时间范围分页查询交易，按交易时间倒序。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `subscriptionId` | string | 否 | 订阅资源名称 |
| `accountId` | string | 否 | 账户资源名称 |
| `providerId` | string | 否 | 供应商资源名称 |
| `currency` | string | 否 | ISO 4217 币种代码 |
| `status` | string | 否 | `pending`、`completed`、`failed`、`cancelled`、`refunded`、`partially_refunded`、`processing` |
| `from` | string | 否 | 交易时间下限 |
| `to` | string | 否 | 交易时间上限 |
| `page` | integer | 否 | 页码，默认 `1` |
| `size` | integer | 否 | 每页数量，`1～200`，默认 `20` |

返回 `{ page, size, total, items }`，见[交易视图](#交易视图)。

返回示例：

```json
{
  "page": 1,
  "size": 20,
  "total": 1,
  "items": [
    {
      "name": "transaction-a1b2",
      "title": "高级会员月费",
      "subscriptionId": "subscription-7c1e",
      "accountId": "account-31ad",
      "providerId": "provider-8f2c",
      "entitlementPeriodId": "entitlement-period-5d92",
      "transactionType": "charge",
      "priceType": "standard",
      "status": "completed",
      "originalAmount": 68.0,
      "actualAmount": 68.0,
      "discountAmount": null,
      "currency": "CNY",
      "discountDescription": null,
      "transactionTime": "2026-01-05T09:31:00+08:00",
      "entitlementStart": "2026-01-05T00:00:00+08:00",
      "entitlementEnd": "2026-02-05T00:00:00+08:00",
      "durationType": "billing_cycle",
      "fixedDays": null,
      "paymentMethod": "alipay",
      "paymentAccount": "family@example.com",
      "transactionReference": "202601050001",
      "externalTransactionId": null,
      "description": null,
      "createdAt": "2026-01-05T09:31:00+08:00"
    }
  ]
}
```

### create_transaction

记录一笔交易，可关联订阅与权益周期。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `name` | string | 是 | 交易名称，展示在列表中，最长 `100` 字符 |
| `originalAmount` | number | 是 | 原价金额 |
| `subscriptionId` | string | 否 | 订阅资源名称 |
| `entitlementPeriodId` | string | 否 | 权益周期资源名称，必须属于同一订阅 |
| `actualAmount` | number | 否 | 实付金额，默认等于 `originalAmount`；与 `originalAmount` 的差额记入 `discountAmount` |
| `currency` | string | 否 | 币种 |
| `transactionType` | string | 否 | `charge`、`refund`、`partial_refund`、`gift`、`manual_adjustment`、`trial_conversion`、`usage_credit`，默认 `charge` |
| `priceType` | string | 否 | 价格类型，默认 `standard` |
| `status` | string | 否 | 交易状态，默认 `completed` |
| `transactionTime` | string | 否 | 交易时间，默认当前时间 |
| `paymentMethod` | string | 否 | 付款方式标识 |
| `paymentAccount` | string | 否 | 付款账户备注 |
| `description` | string | 否 | 交易备注，最长 `1000` 字符 |
| `transactionReference` | string | 否 | 支付流水号或订单号 |

账户与供应商字段自动从订阅或权益周期继承；权益周期属于其他订阅时返回 `INVALID_ARGUMENT`。返回 `{ created: true, transaction }`。

返回示例（`originalAmount: 688`、`actualAmount: 618`，差额记入 `discountAmount`）：

```json
{
  "created": true,
  "transaction": {
    "name": "transaction-c8d1",
    "title": "2025 年度续费",
    "subscriptionId": "subscription-7c1e",
    "accountId": "account-31ad",
    "providerId": "provider-8f2c",
    "entitlementPeriodId": "entitlement-period-5d92",
    "transactionType": "charge",
    "priceType": "standard",
    "status": "completed",
    "originalAmount": 688.0,
    "actualAmount": 618.0,
    "discountAmount": 70.0,
    "currency": "CNY",
    "discountDescription": null,
    "transactionTime": "2025-12-01T00:00:00+08:00",
    "entitlementStart": "2026-01-05T00:00:00+08:00",
    "entitlementEnd": "2027-01-05T00:00:00+08:00",
    "durationType": "billing_cycle",
    "fixedDays": null,
    "paymentMethod": "alipay",
    "paymentAccount": "family@example.com",
    "transactionReference": "202512010007",
    "externalTransactionId": null,
    "description": "双十二优惠",
    "createdAt": "2026-01-05T10:02:00+08:00"
  }
}
```

### delete_transaction

删除单条交易记录。

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `name` | string | 是 | 交易资源名称 |

返回 `{ deleted: true, transaction }`。

返回示例：

```json
{
  "deleted": true,
  "transaction": {
    "name": "transaction-c8d1",
    "title": "2025 年度续费",
    "subscriptionId": "subscription-7c1e",
    "accountId": "account-31ad",
    "providerId": "provider-8f2c",
    "entitlementPeriodId": "entitlement-period-5d92",
    "transactionType": "charge",
    "priceType": "standard",
    "status": "completed",
    "originalAmount": 688.0,
    "actualAmount": 618.0,
    "discountAmount": 70.0,
    "currency": "CNY",
    "discountDescription": null,
    "transactionTime": "2025-12-01T00:00:00+08:00",
    "entitlementStart": "2026-01-05T00:00:00+08:00",
    "entitlementEnd": "2027-01-05T00:00:00+08:00",
    "durationType": "billing_cycle",
    "fixedDays": null,
    "paymentMethod": "alipay",
    "paymentAccount": "family@example.com",
    "transactionReference": "202512010007",
    "externalTransactionId": null,
    "description": "双十二优惠",
    "createdAt": "2026-01-05T10:02:00+08:00"
  }
}
```

## 返回对象字段

### 订阅视图

| 字段 | 说明 |
| --- | --- |
| `name` | 订阅资源名称 |
| `providerId` / `providerName` | 供应商资源名称与显示名 |
| `accountId` / `accountName` | 账户资源名称与账户名称 |
| `planId` / `planName` | 套餐资源名称与套餐名称，优先取当前权益周期的套餐 |
| `iconImage` / `priority` | 图标与排序优先级 |
| `autoCreated` | 是否为权益周期自动生成的随附订阅 |
| `currency` | 套餐币种 |
| `renewalType` / `paymentType` | 套餐的续费方式与付款方式 |
| `category` / `model` / `tags` | 套餐的业务分类、商业模式与标签名称 |
| `createdAt` | 创建时间 |
| `entitlement` | 当前权益周期视图，没有权益周期时为 `null` |

### 权益周期视图

| 字段 | 说明 |
| --- | --- |
| `name` | 权益周期资源名称 |
| `title` | 权益周期标题 |
| `subscriptionId` / `parentPeriodId` / `transactionId` | 关联的订阅、父周期与交易 |
| `accountId` / `providerId` / `planId` / `planName` | 关联的账户、供应商与套餐 |
| `periodType` / `source` | 周期类型与来源 |
| `status` / `effectiveStatus` | 存储状态与按当前时间推导的实际状态 |
| `autoRenew` / `included` | 是否自动续费；是否为随附周期 |
| `startDate` / `endDate` / `nextBillingDate` | 有效期与预计扣费时间 |
| `estimatedNextBillingAmount` / `estimatedNextBillingCurrency` | 预计扣费金额与币种 |
| `membershipTier` / `description` | 会员等级标签与备注 |
| `createdAt` | 创建时间 |

### 交易视图

| 字段 | 说明 |
| --- | --- |
| `name` / `title` | 交易资源名称与交易名称 |
| `subscriptionId` / `accountId` / `providerId` / `entitlementPeriodId` | 关联资源 |
| `transactionType` / `priceType` / `status` | 交易类型、价格类型与状态 |
| `originalAmount` / `actualAmount` / `discountAmount` | 原价、实付与优惠金额 |
| `currency` / `discountDescription` | 币种与优惠说明 |
| `transactionTime` | 交易时间 |
| `entitlementStart` / `entitlementEnd` / `durationType` / `fixedDays` | 覆盖的权益区间与时长类型 |
| `paymentMethod` / `paymentAccount` / `transactionReference` / `externalTransactionId` | 付款信息与流水号 |
| `description` / `createdAt` | 备注与创建时间 |

### 订阅汇总

`get_subscription` 返回的 `summary` 字段：

| 字段 | 说明 |
| --- | --- |
| `activePeriodCount` / `periodCount` | 生效周期数与周期总数 |
| `upcomingCount` / `renewalCount` / `expiryCount` | 近期续费与到期事项数量 |
| `transactionCount` | 交易数量 |
| `spendGroups` | 按币种汇总的实付金额：`currency`、`total`、`currentMonth`、`monthlyAverage`、`transactionCount` |

### 配置资源视图

`list_catalog` 与 `get_subscription().plan` 返回的字段：

| 资源 | 字段 |
| --- | --- |
| `Provider` | `name`、`displayName`、`website`、`iconImage`、`description` |
| `Account` | `name`、`title`、`providerId`、`accountIdentifier`、`avatarImage`、`profileUrl`、`description`、`defaultPaymentMethod`、`defaultPaymentAccount`、`defaultCurrency`、`tags` |
| `Plan` | `planId`、`planName`、`providerId`、`categoryId`、`modelId`、`description`、`currency`、`renewalType`、`paymentType`、`membershipTier`、`tierOrder`、`active`、`benefitTypes`、`tags`、`includedPlanIds`、`effectiveStartDate`、`effectiveEndDate`、`prices`（`billingCycle`、`customInterval`、`customIntervalUnit`、`standardPrice`） |
| `Category` / `Model` / `BenefitType` | `name`、`id`、`title`、`description`、`iconImage`（`BenefitType` 无 `iconImage`）、`hidden` |
| `PaymentMethod` | `name`、`id`、`title`、`iconImage`、`description` |
| `Tag` | `name`、`id`、`title` |

## 典型调用流程

记录一次新购买的订阅：

1. 用 `list_catalog` 查询供应商与套餐资源名称：

```json
{ "kind": "Provider", "keyword": "Netflix" }
```

2. 用 `create_subscription` 新建订阅：

```json
{ "providerId": "provider-8f2c", "accountId": "account-31ad", "planId": "plan-9b47" }
```

3. 用 `create_entitlement_period` 记录权益周期，同时写入本次扣费：

```json
{
  "subscriptionId": "subscription-7c1e",
  "periodType": "regular",
  "source": "purchase",
  "originalAmount": 68,
  "currency": "CNY"
}
```

补录一笔历史扣费：

```json
{
  "name": "2025 年度续费",
  "subscriptionId": "subscription-7c1e",
  "entitlementPeriodId": "entitlement-period-5d92",
  "originalAmount": 688,
  "actualAmount": 618,
  "currency": "CNY",
  "transactionTime": "2025-12-01",
  "transactionType": "charge",
  "status": "completed"
}
```

## 与其余接口的关系

MCP 工具复用控制台服务与查询逻辑，行为与 [REST API](rest-api.md) 保持一致：

- 写入只落地扩展资源，不触发控制台的表单校验流程，但会做关联一致性校验（账户/套餐是否属于同一供应商、权益周期是否属于同一订阅、套餐模板是否已被占用）。
- 删除订阅默认不级联，需要显式传 `cascade=true`；删除权益周期始终级联其交易与随附周期。
- 主题端展示与 Finder 数据来自同一批扩展资源，MCP 写入后可立即在 `/subscriptions` 页面看到，见[主题开发适配文档](theme-api.md)。
- 所有工具只返回挑选后的视图字段，不暴露 `apiVersion`、`kind` 等扩展协议细节。
