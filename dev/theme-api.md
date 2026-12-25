# 主题开发适配文档：订阅列表与详情页

本文面向两类读者：

- **主题开发者**：为插件的 `/subscriptions` 列表页与 `/subscriptions/{name}` 详情页提供模板。
- **插件维护者**：按本文的契约改造插件路由与页面模型。

> 本次改造的核心结论：**可行**。插件通过 `RouterFunction` 注册公共路由，由主题提供 `subscriptions` / `subscription` 模板；插件**不内置默认模板**。列表沿用 `/subscriptions`，详情使用 `/subscriptions/{name}`。

- 插件最低版本：`1.0.0`
- Halo 最低版本：`>= 2.27.0`

---

## 1. 可行性调研结论

### 1.1 结论摘要

| 调研项 | 结论 | 依据 |
| --- | --- | --- |
| 插件能否注册根级主题路由 | 可以。项目现有 `/subscriptions` 即通过 `@Bean RouterFunction` 注册 | 现有实现 `SubscriptionThemeRouter` |
| 能否在 `/subscriptions` 下增加详情路由 | 可以。`/subscriptions` 与 `/subscriptions/{name}` 路径不同，可同时注册 | Spring `RouterFunction` 路径匹配 |
| 能否注册带路径参数的详情页 | 可以。`GET /subscriptions/{name}` 可读取 `metadata.name` | Halo 官方模板路由示例、同类插件 |
| 主题能否提供同名模板覆盖 | 可以。Halo 按主题 `templates/<name>.html` 解析 | `DefaultViewNameResolver` |
| 不内置默认模板是否可行 | 可行，但主题未提供模板时路由不可用 | 见 1.3 |
| 是否影响 `/subscriptions` | 列表路由沿用 `/subscriptions`，并扩展分页模型 | 本方案扩展原列表页 |
| 主要风险 | 与 Halo 单页面 slug 冲突；缺模板导致 500 | 见 1.4 |

**推荐方案**：新增两条路由，模板完全由主题提供；路由在渲染前检查主题模板是否存在，缺失时返回 `404`。

### 1.2 机制说明

1. 插件中的 `RouterFunction<ServerResponse>` 会被 Halo 注册到主题端路由，根级路径（如 `/moments`、`/subscriptions`）可用。
2. 主题模板解析规则：主题 `templates/<模板名>.html` 存在时使用主题模板；否则回退到插件模板 `plugin:<插件名>:<模板名>`。
3. 本项目**不提供插件模板**，因此只有在主题提供对应模板时页面才可渲染。

### 1.3 无默认模板的代价

Halo 的 `TemplateNameResolver.resolveTemplateNameOrDefault` 在主题没有同名模板时，会返回插件默认模板名 `plugin:plugin-subscriptions:<模板名>`。如果插件也没有该模板，Thymeleaf 会在渲染阶段抛出模板不存在异常，最终表现为 **HTTP 500**。

因此本方案要求：

- 渲染前调用 `TemplateNameResolver.isTemplateAvailableInTheme(exchange, name)` 检查主题模板。
- 主题模板缺失时直接返回 **404**，不要让异常冒泡成 500。
- 主题至少提供 `subscriptions.html` 与 `subscription.html` 两个模板，功能才完整。

> 如果希望插件“开箱即用”，需要内置默认模板；本方案按需求明确不提供。

### 1.4 已知风险

| 风险 | 说明 | 处理建议 |
| --- | --- | --- |
| 与单页面 slug 冲突 | Halo 单页面路由可按 `/{slug}` 精确匹配；若存在 slug 为 `subscriptions` 的单页面，会与本路由竞争 | 避免创建 `subscriptions` slug 的单页面；冲突时调整单页面 slug |
| 主题模板缺失 | 无默认模板时页面返回 404 | 主题安装后补齐两个模板；在主题文档中注明依赖 |
| 模板名变更 | 模板名属于公共契约 | 不轻易改名；如需改名按破坏性变更处理 |
| 路由优先级 | 插件路由与 Halo 主题路由的先后顺序由 Halo 管理 | 不在主题中配置与 `/subscriptions` 重叠的路由规则 |

### 1.5 调研依据

- [在插件中提供主题模板](https://docs.halo.run/developer-guide/plugin/api-reference/server/template-for-theme)
- [与主题集成](https://docs.halo.run/developer-guide/plugin/theme-integration)
- [主题侧与插件集成](https://docs.halo.run/developer-guide/theme/plugin-integration)
- Halo 源码：`DefaultTemplateNameResolver`、`DefaultViewNameResolver`、`DefaultPluginRouterFunctionRegistry`、`SinglePageRoute`
- 同类实现参考：[plugin-software](https://github.com/jiewenhuang/plugin-software)（`SoftwareThemeRouter`，插件注册公共路由，主题提供模板）

---

## 2. 路由契约

### 2.1 路由一览

| 路由 | 用途 | 主题模板 | 状态 |
| --- | --- | --- | --- |
| `GET /subscriptions` | 订阅列表首页 | `subscriptions.html` | 扩展现有列表页 |
| `GET /subscriptions/page/{page}` | 订阅列表分页 | `subscriptions.html` | 新增 |
| `GET /subscriptions/{name}` | 订阅详情 | `subscription.html` | 新增 |

说明：

- `/subscriptions/{name}` 是 `/subscriptions` 的子路由，二者路径不同，不会互相匹配。
- `{name}` 为订阅资源的 `metadata.name`，不是套餐资源名 `spec.planId`。
- 详情页只展示未删除的订阅；已删除或不存在时返回 `404`。
- 路由只读，不接受写操作。

### 2.2 列表页分页路径

| 参数 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `page` | `int` | `1` | 路径参数，页码从 `1` 开始；非法值按 `1` 处理 |

每页条数由插件设置「主题页面」分组中的 `pageSize` 控制，范围为 `1`～`200`，默认 `10`；不再通过 `page`、`size` 查询参数控制分页。

示例：

```text
/subscriptions
/subscriptions/page/2
```

### 2.3 状态码约定

| 场景 | 状态码 |
| --- | --- |
| 主题模板存在且数据正常 | `200` |
| 主题未提供对应模板 | `404` |
| 详情记录的 `name` 不存在或已删除 | `404` |
| 列表请求参数非法 | 回退默认值后正常渲染 |

> `/subscriptions` 与 `/subscriptions/{name}` 都依赖主题模板。模板缺失时应统一返回 404，而不是让 `TemplateNameResolver` 回退到不存在的插件模板后抛出渲染异常（见第 9 节）。

---

## 3. 模板解析与覆盖规则

### 3.1 模板位置

主题需提供：

```text
templates/
├── subscriptions.html          # 列表页
└── subscription.html   # 详情页
```

插件侧不提供 `src/main/resources/templates/` 下的默认模板。

### 3.2 解析顺序

1. 路由检查主题是否存在 `templates/subscriptions.html`（或 `subscription.html`）。
2. 存在：使用主题模板渲染。
3. 不存在：返回 `404`。

### 3.3 主题模板结构建议

Halo 2.26.0 起，主题模板可调用布局契约复用页头、页脚：

```html
<!DOCTYPE html>
<html
  lang="zh-CN"
  xmlns:th="https://www.thymeleaf.org"
  th:replace="~{layout :: html(head = ~{::head}, content = ~{::content})}"
>
  <th:block th:fragment="head">
    <title>我的订阅</title>
  </th:block>
  <body>
    <th:block th:fragment="content">
      <!-- 页面正文 -->
    </th:block>
  </body>
</html>
```

主题不支持布局契约时，Halo 使用 fallback 布局；不要依赖某个主题私有的变量或片段。

---

## 4. 列表页模板变量

| 变量 | 类型 | 说明 |
| --- | --- | --- |
| `subscriptions` | `List<SubscriptionVo>` | 当前页订阅记录，按创建时间倒序 |
| `subscriptionPage` | `ListResult<SubscriptionVo>` | 完整分页对象，供要求 `page`、`totalPages`、`hasPrevious()`、`hasNext()` 的公共分页组件使用 |
| `total` | `long` | 全部未删除订阅总数，不是当前页数量 |
| `page` | `int` | 当前页码，从 `1` 开始 |
| `size` | `int` | 每页数量，由插件设置 `theme.pageSize` 决定，默认 `10` |
| `totalPages` | `long` | 总页数 |
| `hasPrevious` | `boolean` | 是否存在上一页 |
| `hasNext` | `boolean` | 是否存在下一页 |
| `_templateId` | `String` | 固定为 `plugin:plugin-subscriptions:subscriptions` |

空数据处理：`subscriptions` 在无数据时为空列表，可直接 `th:each`，不要假定为 `null`。

---

## 5. 详情页模板变量

| 变量 | 类型 | 说明 |
| --- | --- | --- |
| `subscription` | `SubscriptionVo` | 当前订阅记录；不存在时路由直接返回 404，模板中不会出现 `null` |
| `transactions` | `List<TransactionVo>` | 该订阅已结算的实际支付交易，按交易时间倒序；无数据时为空列表 |
| `_templateId` | `String` | 固定为 `plugin:plugin-subscriptions:subscription` |
| `haloCommentEnabled` | `Boolean` | Halo 提供的评论可用条件，评论组件启用且站点评论开启时为 `true` |

> 详情页只暴露当前应展示的一条权益周期（`subscription.entitlement`）。权益历史不在本次契约内。
>
> `transactions` 只包含已结算（`completed`、`refunded`、`partially_refunded`）的交易，不包含付款账户、交易编号与外部交易 ID。

评论主体固定为 `group="subscription.plugin.firefly.i"`、`kind="Subscription"`、`name=${subscription.id}`（即 `metadata.name`），详见 6.3 节。

---

## 6. 主题模板示例（主题侧实现，非插件内置）

### 6.1 列表页 `templates/subscriptions.html`

```html
<!DOCTYPE html>
<html
  lang="zh-CN"
  xmlns:th="https://www.thymeleaf.org"
  th:replace="~{layout :: html(head = ~{::head}, content = ~{::content})}"
>
  <th:block th:fragment="head">
    <title>我的订阅</title>
  </th:block>
  <body>
    <th:block th:fragment="content">
      <header>
        <h1>我的订阅</h1>
        <p>共 <span th:text="${total}">0</span> 项</p>
      </header>

      <section th:if="${subscriptions.isEmpty()}">
        <p>暂无订阅记录。</p>
      </section>

      <section th:unless="${subscriptions.isEmpty()}">
        <article th:each="s : ${subscriptions}">
          <a th:href="@{/subscriptions/{name}(name=${s.id})}">
            <strong th:text="${s.planName}">套餐名称</strong>
          </a>
          <span th:if="${!#strings.isEmpty(s.provider)}" th:text="${s.provider}"></span>
          <span th:if="${s.entitlement != null}" th:class="|status status-${s.entitlement.status}|"
                th:text="${s.entitlement.status}"></span>
        </article>
      </section>

      <nav th:if="${totalPages > 1}">
        <a th:if="${hasPrevious}" th:href="@{/subscriptions/page/{page}(page=${page - 1})}">上一页</a>
        <span th:text="|${page} / ${totalPages}|"></span>
        <a th:if="${hasNext}" th:href="@{/subscriptions/page/{page}(page=${page + 1})}">下一页</a>
      </nav>
    </th:block>
  </body>
</html>
```

### 6.2 详情页 `templates/subscription.html`

```html
<!DOCTYPE html>
<html
  lang="zh-CN"
  xmlns:th="https://www.thymeleaf.org"
  th:replace="~{layout :: html(head = ~{::head}, content = ~{::content})}"
>
  <th:block th:fragment="head">
    <title th:text="${subscription.planName}">订阅详情</title>
  </th:block>
  <body>
    <th:block th:fragment="content">
      <p><a th:href="@{/subscriptions}">返回列表</a></p>

      <h1 th:text="${subscription.planName}">套餐名称</h1>
      <p th:if="${!#strings.isEmpty(subscription.provider)}" th:text="${subscription.provider}"></p>

      <dl th:if="${subscription.entitlement != null}">
        <dt>状态</dt>
        <dd th:text="${subscription.entitlement.status}"></dd>
        <dt>有效期</dt>
        <dd>
          <span th:text="${#temporals.format(subscription.entitlement.startDate, 'yyyy-MM-dd')}"></span>
          -
          <span th:text="${#temporals.format(subscription.entitlement.endDate, 'yyyy-MM-dd')}"></span>
        </dd>
        <dt th:if="${subscription.entitlement.nextBillingDate != null}">下次扣费</dt>
        <dd th:if="${subscription.entitlement.nextBillingDate != null}">
          <span th:text="${#temporals.format(subscription.entitlement.nextBillingDate, 'yyyy-MM-dd')}"></span>
          <span th:if="${subscription.entitlement.estimatedNextBillingAmount != null}"
                th:text="${subscription.currencySymbol + ' ' + #numbers.formatDecimal(subscription.entitlement.estimatedNextBillingAmount, 1, 2)}"></span>
        </dd>
      </dl>

      <section th:if="${!#strings.isEmpty(subscription.planDescription)}">
        <h2>套餐说明</h2>
        <p th:text="${subscription.planDescription}"></p>
      </section>

      <section th:if="${!subscription.benefitTypes.isEmpty()}">
        <h2>权益</h2>
        <span th:each="bt : ${subscription.benefitTypes}" th:text="${bt}"></span>
      </section>

      <section th:if="${!subscription.tags.isEmpty()}">
        <h2>标签</h2>
        <span th:each="tag : ${subscription.tags}" th:text="${tag}"></span>
      </section>

      <section th:if="${haloCommentEnabled}">
        <h2>评论</h2>
        <halo:comment
          group="subscription.plugin.firefly.i"
          kind="Subscription"
          th:attr="name=${subscription.id}"
        />
      </section>
    </th:block>
  </body>
</html>
```

### 6.3 详情页评论

插件已实现 `Subscription` 的评论主体扩展点（`CommentSubject<Subscription>`），主题只需在详情模板中渲染 Halo 提供的 `<halo:comment>` 标签：

- `group`：`subscription.plugin.firefly.i`
- `kind`：`Subscription`
- `name`：`subscription.id`，即订阅的 `metadata.name`
- 显示条件：使用 Halo 提供的 `haloCommentEnabled`，不要自行判断是否安装某个评论插件。

```html
<section th:if="${haloCommentEnabled}">
  <h2>评论</h2>
  <halo:comment
    group="subscription.plugin.firefly.i"
    kind="Subscription"
    th:attr="name=${subscription.id}"
  />
</section>
```

实现该扩展点后，评论永久链接可指向订阅详情页；管理端评论列表的来源展示由控制台 UI 扩展点提供，见 9.6 节。未实现这些扩展点时评论仍可提交与展示，但评论来源会显示为「未知」。评论的开启、审核、匿名等策略由 Halo 设置与评论组件插件统一控制，插件不重复提供开关。

---

## 7. `SubscriptionVo` 字段参考

`SubscriptionVo` 是主题端唯一的数据视图对象，列表与详情共用。**所有金额字段均不做币种换算。**

### 7.1 基本信息

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `String` | 订阅资源名，即 `metadata.name`，用作详情页路径参数 |
| `createdAt` | `Instant` | 创建时间 |
| `iconImage` | `String` | 订阅图标图片地址，仅图片类型 |

### 7.2 供应商（Provider）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `provider` | `String` | 供应商显示名称（优先取 Provider 的 `displayName`，缺失时回退订阅自身文本或 `providerId`） |
| `providerId` | `String` | 供应商资源名 |
| `providerWebsite` | `String` | 供应商官网 |
| `providerIconImage` | `String` | 供应商图标图片地址，仅图片类型 |
| `providerDescription` | `String` | 供应商描述 |

### 7.3 账户（Account）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `accountId` | `String` | 账户资源名 |
| `accountName` | `String` | 账户显示名称 |
| `accountAvatarImage` | `String` | 账户头像图片地址，仅图片类型 |

### 7.4 套餐（Plan）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `planId` | `String` | 套餐资源名（优先取当前权益周期关联的套餐，缺失时回退订阅自身套餐） |
| `planName` | `String` | 套餐名称 |
| `planDescription` | `String` | 套餐描述 |
| `categoryId` | `String` | 业务分类 ID |
| `category` | `String` | 业务分类显示名称（找不到时回退为 ID） |
| `modelId` | `String` | 商业模式 ID |
| `model` | `String` | 商业模式显示名称（找不到时回退为 ID） |
| `benefitTypes` | `List<String>` | 权益类型显示名称列表，无数据时为空列表 |
| `tags` | `List<String>` | 标签名称列表，无数据时为空列表 |

### 7.5 费用与周期

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `currency` | `String` | 币种 ISO 4217 代码（已规范化，未知值回退 `CNY`） |
| `currencyLabel` | `String` | 币种本地化标签，例如简体中文「人民币」、英文「Chinese Yuan」 |
| `currencySymbol` | `String` | 币种符号，例如「¥」 |
| `prices` | `List<PlanPriceVo>` | 套餐参考价格列表，无数据时为空列表 |
| `currentPrice` | `PlanPriceVo` | 当前计费周期对应的套餐参考价格，无法确定时为 `null` |
| `renewalType` | `String` | 续费机制，例如 `auto_renew`、`manual_renew`、`non_renewing` |
| `paymentType` | `String` | 付款机制，例如 `fixed`、`tiered`、`free` |
| `membershipTier` | `Boolean` | 是否为会员档位 |
| `tierOrder` | `String` | 档位排序值 |

> `prices` 为套餐参考价格；详情页的实际支付金额来自独立的 `transactions` 变量。`prices` 中每项结构见 7.7 节。
>
> `currentPrice` 表示当前订阅正在使用的计费周期与价格：用当前权益周期的开始、结束时间匹配 `prices` 中时长一致的计费周期，匹配不到时回退 `prices` 的第一条；套餐未配置价格时为 `null`。其中 `standardPrice` 优先取当前权益周期关联交易的实际支付金额（`actualAmount`），没有实际支付记录时回退套餐标准价格。其结构与 `prices` 中每项相同，见 7.7 节，可直接用 `${subscription.currentPrice.billingCycleLabel}`、`${subscription.currentPrice.standardPrice}` 展示。

### 7.6 当前权益周期

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `entitlement` | `EntitlementPeriodVo` | 当前应展示的权益周期，无可用周期时为 `null` |

选择规则：优先取生效中（含暂停）周期，其次取待生效周期，否则取开始时间最新的一条。

`EntitlementPeriodVo` 字段见 7.8 节。

### 7.7 `PlanPriceVo`（套餐参考价格）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `billingCycle` | `String` | 计费周期，例如 `monthly`、`yearly`、`custom`、`one_time` |
| `billingCycleLabel` | `String` | 计费周期本地化标签，随主题当前语言变化，例如「每月」/「Monthly」，自定义周期形如「每 3 周」/「Every 3 weeks」 |
| `customInterval` | `Integer` | 自定义周期数值，仅 `billingCycle = custom` 时有意义 |
| `customIntervalUnit` | `String` | 自定义周期单位：`day` / `week` / `month` / `year` |
| `customIntervalUnitLabel` | `String` | 自定义周期单位本地化标签，英文按数值区分单复数（`week` / `weeks`） |
| `standardPrice` | `Double` | 参考价格（每周期）；`currentPrice` 中优先为实际支付金额，缺失时回退标准价格 |

> 标签字段（`billingCycleLabel`、`customIntervalUnitLabel`、`currencyLabel` 等）按 Halo 解析出的主题当前语言输出，解析顺序与主题模板的 `${#locale}` 一致：`language` 查询参数、`language` Cookie、已登录用户的语言偏好、`Accept-Language` 请求头。目前提供简体中文（源语言，默认回退）与英文；未匹配到语言时保持源语言，不要在前端再次拼接或翻译这些字段。原始代码字段（`billingCycle`、`customIntervalUnit`、`currency`）不随语言变化，需要自定义文案时可基于代码自行映射。

### 7.8 `EntitlementPeriodVo`（当前权益周期）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `String` | 权益周期资源名 |
| `name` | `String` | 权益周期名称 |
| `status` | `String` | 展示状态，见第 8 节 |
| `periodType` | `String` | 周期类型 |
| `source` | `String` | 权益来源 |
| `included` | `Boolean` | 是否为随附会员自动生成的权益周期，主题可据此展示「随附」标签 |
| `startDate` | `OffsetDateTime` | 开始时间 |
| `endDate` | `OffsetDateTime` | 结束时间 |
| `autoRenew` | `Boolean` | 是否自动续费 |
| `nextBillingDate` | `OffsetDateTime` | 下次扣费时间 |
| `estimatedNextBillingAmount` | `Double` | 预计下次扣费金额 |
| `estimatedNextBillingCurrency` | `String` | 预计下次扣费币种代码 |
| `estimatedNextBillingCurrencyLabel` | `String` | 预计下次扣费币种本地化标签 |
| `membershipTier` | `String` | 所属会员档位 |

### 7.9 `TransactionVo`（实际支付交易）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `String` | 交易资源名 |
| `name` | `String` | 交易名称或描述 |
| `transactionType` | `String` | 交易类型，例如 `charge`、`refund`、`partial_refund` |
| `priceType` | `String` | 价格类型，例如 `standard`、`promotional`、`trial`、`free` |
| `originalAmount` | `Double` | 原价（优惠前） |
| `actualAmount` | `Double` | 实际支付金额；退款为负数，缺失时回退原价 |
| `paidAmount` | `Double` | 展示用实付金额：优先 `actualAmount`，为空时取 `originalAmount` |
| `discountAmount` | `Double` | 折扣金额 |
| `discountDescription` | `String` | 折扣或优惠说明 |
| `currency` | `String` | 交易币种 ISO 4217 代码 |
| `currencyLabel` | `String` | 币种本地化标签 |
| `currencySymbol` | `String` | 币种符号 |
| `transactionTime` | `OffsetDateTime` | 实际交易时间 |
| `status` | `String` | 交易状态，仅 `completed`、`refunded`、`partially_refunded` 会出现在列表中 |

---

## 8. 状态语义

`entitlement.status` 按**当前时间实时推导**，不是简单读取落库值：

| 状态值 | 含义 | 推导规则 |
| --- | --- | --- |
| `active` | 生效中 | 落库状态为 `active` 且在有效期内 |
| `paused` | 已暂停 | 落库状态为 `paused` 且在有效期内 |
| `pending` | 待生效 | 当前时间早于 `startDate` |
| `expired` | 已过期 | 当前时间晚于 `endDate` |
| `revoked` | 已撤销 | 落库状态为 `revoked`，保持不变 |

主题可直接把状态值用作 CSS 类名，例如 `status status-active`。

---

## 9. 插件侧实施设计

> 本节记录插件侧实现，供插件维护者参考；主题开发者可直接跳过。

### 9.1 改动文件

| 文件 | 改动 |
| --- | --- |
| `src/main/java/i/firefly/subscriptions/subscription/web/SubscriptionThemeRouter.java` | 扩展 `/subscriptions` 列表路由并新增 `/subscriptions/{name}` 详情路由；复用 `SubscriptionFinder`；增加模板存在性检查 |
| `src/main/java/i/firefly/subscriptions/subscription/web/SubscriptionPageModel.java` | 新增列表分页模型与详情模型工厂 |
| `src/main/java/i/firefly/subscriptions/subscription/comment/SubscriptionCommentSubject.java` | 实现 `CommentSubject<Subscription>`，为详情页评论提供主体展示与永久链接 |
| `console/src/index.ts` | 注册控制台 UI 扩展点 `comment:subject-ref:create`，展示评论来源并跳转订阅详情 |
| `src/main/java/.../subscription/comment/SubscriptionCommentReconciler.java` | 监听订阅记录的新评论并发布插件事件 |
| `src/main/java/.../subscription/comment/SubscriptionCommentNotificationPublisher.java` | 将新评论转换为 Halo 通知原因并发送 |
| `src/main/java/.../subscription/comment/CommentNotificationSubscriptionManager.java` | 按插件设置维护评论通知接收人的通知订阅 |
| `src/main/resources/extensions/notification-reason-types.yaml` | 新增 `plugin-subscriptions-new-comment` 通知类型 |
| `src/main/resources/extensions/notification-templates.yaml` | 新增订阅新评论通知模板 |
| `src/main/resources/extensions/settings.yaml` | 新增「评论通知」设置组（启用开关与接收用户） |
| `src/test/java/.../SubscriptionThemeRouterTest.java` | 新增两条新路由的单元测试 |
| `src/test/java/.../SubscriptionTemplateTest.java` | 删除或改写：插件已不再内置模板，该测试依赖的 `templates/subscriptions.html` 已不存在 |
| `README.md`、本文档 | 同步路由与模板契约 |

### 9.2 路由实现草案

```java
@Bean
RouterFunction<ServerResponse> subscriptionThemeRouterFunction() {
    return route().GET("/subscriptions", this::renderSubscriptionListPage)
            .GET("/subscriptions/page/{page}", this::renderSubscriptionListPage)
            .GET("/subscriptions/{name}", this::renderSubscriptionDetailPage)
            .build();
}
```

列表与详情统一复用 Finder，并在查询前检查主题模板：

```java
private Mono<ServerResponse> renderSubscriptionListPage(ServerRequest request) {
    var page = positiveInt(Optional.ofNullable(request.pathVariables().get("page")), 1);
    return renderThemeTemplate(
            request,
            SubscriptionPageModel.TEMPLATE_NAME,
            () -> listPageSize()
                    .flatMap(size -> subscriptionFinder.list(page, size).map(SubscriptionPageModel::listModel)));
}

private Mono<Integer> listPageSize() {
    return settingFetcher
            .fetch(SETTING_GROUP, ThemeSetting.class)
            .defaultIfEmpty(ThemeSetting.defaults())
            .map(ThemeSetting::pageSizeOrDefault);
}

private Mono<ServerResponse> renderSubscriptionDetailPage(ServerRequest request) {
    return subscriptionFinder
            .get(request.pathVariable("name"))
            .flatMap(subscription -> subscriptionFinder
                    .listTransactions(subscription.getId())
                    .collectList()
                    .flatMap(transactions -> renderThemeTemplate(
                            request,
                            SubscriptionPageModel.DETAIL_TEMPLATE_NAME,
                            () -> Mono.just(SubscriptionPageModel.detailModel(subscription, transactions)))))
            .switchIfEmpty(Mono.defer(() -> ServerResponse.notFound().build()));
}
```

模板存在性检查（避免 500）：

```java
private Mono<ServerResponse> renderThemeTemplate(
        ServerRequest request, String templateName, Supplier<Mono<Map<String, Object>>> modelSupplier) {
    return templateNameResolver
            .isTemplateAvailableInTheme(request.exchange(), templateName)
            .filter(Boolean::booleanValue)
            .flatMap(available ->
                    modelSupplier.get().flatMap(model -> ServerResponse.ok().render(templateName, model)))
            .switchIfEmpty(Mono.defer(() -> ServerResponse.notFound().build()));
}
```

模型装配（位于 `SubscriptionPageModel`）：

```java
public static final String TEMPLATE_NAME = "subscriptions";
public static final String DETAIL_TEMPLATE_NAME = "subscription";

public static Map<String, Object> listModel(ListResult<SubscriptionVo> result) {
    var model = new HashMap<String, Object>();
    model.put("subscriptions", result.getItems());
    model.put("subscriptionPage", result);
    model.put("total", result.getTotal());
    model.put("page", result.getPage());
    model.put("size", result.getSize());
    model.put("totalPages", result.getTotalPages());
    model.put("hasPrevious", result.hasPrevious());
    model.put("hasNext", result.hasNext());
    model.put(ModelConst.TEMPLATE_ID, "plugin:plugin-subscriptions:" + TEMPLATE_NAME);
    return model;
}

public static Map<String, Object> detailModel(
        SubscriptionVo subscription, List<TransactionVo> transactions) {
    var model = new HashMap<String, Object>();
    model.put("subscription", subscription);
    model.put("transactions", transactions == null ? List.of() : transactions);
    model.put(ModelConst.TEMPLATE_ID, "plugin:plugin-subscriptions:" + DETAIL_TEMPLATE_NAME);
    return model;
}
```

构造函数注入 `TemplateNameResolver`、`SubscriptionFinder` 与 `ReactiveSettingFetcher`。列表首页沿用 `/subscriptions`，分页使用 `/subscriptions/page/{page}`；Finder 使用设置组 `theme` 中的 `pageSize` 获取数据，未配置时默认每页 10 条；详情路由复用同一个 Finder。

### 9.3 数据来源

- 列表使用 `SubscriptionFinder.list(page, size)`：只返回未删除记录，按创建时间倒序，并完成供应商、账户、套餐、分类、标签与权益周期的关联解析。
- 详情使用 `SubscriptionFinder.get(name)`：记录不存在或已删除时为空，路由返回 `404`。
- 详情同时使用 `SubscriptionFinder.listTransactions(name)` 读取该订阅已结算的实际支付交易，按交易时间倒序。
- 不要直接使用 `ReactiveExtensionClient` 在各路由中重复加载关联资源；`SubscriptionFinderImpl.loadReferences()` 已做一次性加载。

### 9.4 与 `/subscriptions` 的关系

- 列表首页仍为 `/subscriptions`，分页路径为 `/subscriptions/page/{page}`，模板名仍为 `subscriptions`。
- 在原模型 `subscriptions` / `total` 基础上增加分页字段（`page`、`size`、`totalPages`、`hasPrevious`、`hasNext`）。这些是新增变量，不删除原有变量。
- 列表数据来源改为 `SubscriptionFinder.list(page, size)`。列表项由原来的基础 `SubscriptionVo` 变为完整 `SubscriptionVo`，供应商、账户、套餐、权益等字段会被填充，字段只增不减。
- 详情路由 `/subscriptions/{name}` 使用 `SubscriptionFinder.get(name)`。
- 兼容修复：原实现依赖已删除的内置模板，主题未提供 `subscriptions.html` 时会渲染失败；统一改为“模板存在性检查 + 404”。

### 9.5 测试要点

- 主题模板存在：`GET /subscriptions` 返回 `200`，模型包含分页字段。
- 主题模板缺失：`GET /subscriptions` 返回 `404`。
- 详情记录存在且模板存在：`GET /subscriptions/{name}` 返回 `200`。
- 详情记录不存在或已删除：返回 `404`。
- 详情模板缺失：返回 `404`。
- 非法 `page`：回退第 1 页；未配置 `theme.pageSize` 时默认每页 10 条，自定义配置生效且不超过 200 条。
- 确认 `/subscriptions` 与 `/subscriptions/{name}` 不会互相匹配。
- 评论主体只匹配 `subscription.plugin.firefly.i` / `Subscription`，并能返回套餐名称与详情页地址。
- 控制台已注册 `comment:subject-ref:create`，评论来源显示为「订阅」并跳转 `SubscriptionPluginDetail`。

### 9.6 控制台评论来源

控制台评论管理列表不读取后端 `CommentSubject`，而是通过 UI 扩展点 `comment:subject-ref:create` 解析来源。插件在 `console/src/index.ts` 中注册：

```ts
import type { Extension } from '@halo-dev/api-client'
import type { CommentSubjectRefProvider } from '@halo-dev/ui-shared'
import type { Subscription } from './api/generated'

export default definePlugin({
  // ...
  extensionPoints: {
    'comment:subject-ref:create'(): CommentSubjectRefProvider[] {
      return [
        {
          kind: 'Subscription',
          group: 'subscription.plugin.firefly.i',
          resolve: (subject: Extension) => {
            const subscription = subject as Subscription
            return {
              label: '订阅',
              title: subscription.spec?.planId ?? subscription.metadata.name,
              route: {
                name: 'SubscriptionPluginDetail',
                params: { name: subscription.metadata.name },
              },
            }
          },
        },
      ]
    },
  },
})
```

`group` 需与 `apiVersion` 前缀一致；`route` 指向控制台的订阅详情路由。评论的永久链接由 Halo 根据后端 `CommentSubject` 生成，无需在 UI 扩展点重复提供 `externalUrl`。

### 9.7 评论通知

订阅详情页收到新评论时，插件通过 Halo 通知系统提醒所配置的管理员：

- 通知类型：`plugin-subscriptions-new-comment`
- 通知模板：`plugin-subscriptions-new-comment-template`
- 接收人设置：插件设置 →「评论通知」，开启后选择接收用户

Halo 只为存在 `notification.halo.run/v1alpha1 Subscription` 订阅记录的用户投递通知，因此插件会在发送前按设置同步接收人的订阅（订阅主体为 `subscription.plugin.firefly.i/v1alpha1` + `Subscription`，不限定名称，覆盖所有订阅记录）。关闭通知或移除用户后，对应订阅会被清理。

通知模板可用变量：`subscriptionName`、`subscriptionTitle`、`subscriptionUrl`、`commenter`、`commentName`、`commentUrl`、`content`。其中 `commentUrl` 已带 `#halo-comment=<commentName>` 锚点，可直接定位到评论。历史评论不会在插件启动时重复通知。

---

## 10. 验收清单

### 主题侧

- [ ] 提供 `templates/subscriptions.html`。
- [ ] 提供 `templates/subscription.html`。
- [ ] 列表页可从 `/subscriptions` 进入，并可翻页。
- [ ] 列表中的订阅可跳转到 `/subscriptions/{metadata.name}`。
- [ ] 详情页在记录不存在时表现为 404，而不是 500。
- [ ] 详情页在 `haloCommentEnabled` 为 `true` 时渲染 `<halo:comment>` 评论区域。
- [ ] 模板使用 `_templateId` 兼容 Halo 的 Head/SEO 扩展（可选）。
- [ ] 深色模式与移动端布局由主题自行适配。

### 插件侧

- [ ] `/subscriptions` 保留原路径与 `subscriptions` 模板名，分页变量为新增。
- [ ] `/subscriptions` 与 `/subscriptions/{name}` 已注册且互不冲突。
- [ ] 主题模板缺失时返回 404，不抛模板异常。
- [ ] 列表只包含未删除订阅，按创建时间倒序。
- [ ] 详情只返回未删除订阅。
- [ ] 详情页通过 `transactions` 暴露已结算的实际支付金额；不暴露账户登录标识、备注、付款账户、交易编号。
- [ ] 已实现 `Subscription` 的 `CommentSubject`，评论来源可展示套餐名称与详情链接。
- [ ] 控制台评论管理的来源显示为「订阅」，点击可进入订阅详情，不再显示「未知」。
- [ ] 插件设置中可开启「评论通知」并选择接收用户；新评论会按配置发送通知。
- [ ] 已删除模板的遗留测试已清理。

---

## 11. 主题 Finder（补充）

插件仍提供 Finder `pluginSubscriptionsFinder`，用于在任意主题模板中读取订阅数据。它与页面路由相互独立：

| 方法 | 参数 | 返回类型 | 空结果 |
| --- | --- | --- | --- |
| `listAll()` | 无 | `Flux<SubscriptionVo>` | 空流 |
| `list(page, size)` | `page` 从 `1` 开始 | `Mono<ListResult<SubscriptionVo>>` | `items` 为空列表，`total` 为 `0` |
| `get(name)` | `metadata.name` | `Mono<SubscriptionVo>` | 空 `Mono` |
| `listTransactions(name)` | `metadata.name` | `Flux<TransactionVo>` | 空流 |
| `count()` | 无 | `Mono<Long>` | `0` |

```html
<div th:with="page = ${pluginSubscriptionsFinder.list(1, 10)}">
  <p>共 <span th:text="${page.total}">0</span> 条</p>
  <div th:each="s : ${page.items}">
    <a th:href="@{/subscriptions/{name}(name=${s.id})}" th:text="${s.planName}"></a>
  </div>
</div>
```

---

## 12. 隐私与字段边界

`SubscriptionVo` 是只读公开视图，以下信息**不会**暴露给主题：

- 账户登录标识（邮箱、手机号、用户名）
- 账户备注
- 付款账户与付款方式
- 交易编号、外部交易 ID、交易备注
- 未结算交易（`pending`、`failed`、`cancelled`、`processing`）

详情页通过 `transactions` 暴露已结算交易的原价、实际支付金额、折扣与交易时间，用于主题展示实际支付价格；列表页不包含交易数据。需要交易编号、付款账户等完整明细时，应在控制台管理端查看。

---

## 13. 版本与兼容性

- 插件最低版本：`1.0.0`
- Halo 最低版本：`>= 2.27.0`
- Finder 名称：`pluginSubscriptionsFinder`
- 列表页面模板名：`subscriptions`
- 详情页面模板名：`subscription`
- 评论主体：`group = subscription.plugin.firefly.i`、`kind = Subscription`、`name = metadata.name`
- 新增路由：`GET /subscriptions/{name}`（列表沿用原有 `GET /subscriptions`）

模板名称、路由、模型字段与 `_templateId` 都属于集成契约。需要破坏性调整时，应升级插件主版本并在本文档记录迁移方式。
