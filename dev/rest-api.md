# REST API 文档

本文档介绍 plugin-subscriptions 提供的 Console REST API 与资源 API。

> 完整 OpenAPI 文档由 `./gradlew generateOpenApiDocs` 生成到 `api-docs/openapi/v3_0/subscriptionApi.json`（该任务需要 Docker 启动 Halo）。生成后可导入 Swagger Editor 查看。

## 资源 API

所有扩展资源均使用：

```text
apiVersion: subscription.plugin.firefly.i/v1alpha1
```

集合路径统一位于 `/apis/subscription.plugin.firefly.i/v1alpha1/{plural}`，包括：

| 资源 | 集合路径 |
| --- | --- |
| Subscription | `/apis/subscription.plugin.firefly.i/v1alpha1/subscriptions` |
| Provider | `/apis/subscription.plugin.firefly.i/v1alpha1/providers` |
| Account | `/apis/subscription.plugin.firefly.i/v1alpha1/accounts` |
| Plan | `/apis/subscription.plugin.firefly.i/v1alpha1/plans` |
| Transaction | `/apis/subscription.plugin.firefly.i/v1alpha1/transactions` |
| EntitlementPeriod | `/apis/subscription.plugin.firefly.i/v1alpha1/entitlementperiods` |
| Category | `/apis/subscription.plugin.firefly.i/v1alpha1/categories` |
| Model | `/apis/subscription.plugin.firefly.i/v1alpha1/models` |
| BenefitType | `/apis/subscription.plugin.firefly.i/v1alpha1/benefittypes` |
| PaymentMethod | `/apis/subscription.plugin.firefly.i/v1alpha1/paymentmethods` |
| Tag | `/apis/subscription.plugin.firefly.i/v1alpha1/tags` |

## Console 自定义接口

分组：`console.api.subscription.plugin.firefly.i/v1alpha1`，由 `SubscriptionConsoleEndpoint` 提供。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` | `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/references` | 获取分类、商业模式、权益、付款方式、标签等引用资源快照 |
| `GET` | `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/subscriptions` | 分页查询订阅，支持 `page`、`size`、`keyword`、`accountId`、`providerId` |
| `GET` | `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/subscriptions/counts` | 订阅数量统计，支持 `providerId` |
| `GET` | `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/subscriptions/used-plans` | 查询已被使用的套餐，支持 `accountId`、`excludeName` |
| `GET` | `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/subscriptions/find-using-plan` | 查询引用指定套餐的订阅 |
| `GET` | `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/subscriptions/{name}/summary` | 订阅详情汇总 |
| `POST` | `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/subscriptions/-/sort` | 按名称列表调整订阅展示顺序 |
| `GET` | `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/statistics` | 订阅金额统计，支持 `months`、`currency`、`dimension` |
| `GET` | `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/append-start` | 计算追加权益周期的起始时间 |
| `GET` | `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/plans` | 分页查询套餐，支持 `providerId` |
| `GET` | `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/settings/resources` | 分页查询可配置引用资源，支持 `kind`、`keyword` |
| `POST` | `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/entitlement-periods/{name}/children/sync` | 同步权益周期子记录 |
| `DELETE` | `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/entitlement-periods/{name}` | 级联删除权益周期 |

## 鉴权

Console 接口要求已登录的 Halo 管理员身份，权限点与 `src/main/resources/extensions/roleTemplate.yaml` 保持一致。
