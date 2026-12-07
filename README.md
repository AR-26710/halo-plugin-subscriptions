# plugin-subscriptions

Halo 订阅记录插件，用于记录和管理各类会员订阅及其权益周期。

## 致谢

控制台 ui 参考 [plugin-ai-foundation](https://github.com/halo-dev/plugin-ai-foundation).

## 功能

- 管理订阅、供应商、账户、套餐与权益周期
- 支持分类、商业模式、权益类型、付款方式与标签等可配置维度
- 记录续费信息与交易记录
- 提供订阅金额统计，不同币种分别汇总，不做汇率换算
- 提供主题端订阅列表、详情页与 Finder，详情页可接入 Halo 评论组件
- 订阅详情页收到新评论时，可按设置提醒指定管理员

## 前台页面

| 路由 | 主题模板 | 说明 |
| --- | --- | --- |
| `GET /subscriptions` | `templates/subscriptions.html` | 订阅列表首页 |
| `GET /subscriptions/page/{page}` | `templates/subscriptions.html` | 订阅列表分页，`page` 从 `1` 开始 |
| `GET /subscriptions/{name}` | `templates/subscription.html` | 订阅详情，`name` 为 `metadata.name` |

单页条数可在插件设置的「主题页面」分组中配置，范围为 1～200 条，默认 10 条。

模板由主题提供，插件不内置默认模板；主题未提供对应模板时返回 404。

完整路由契约、模板变量、`SubscriptionVo` 字段与模板示例见 [主题开发适配文档](dev/theme-api.md)。

## 主题 Finder

插件提供 `pluginSubscriptionsFinder`，可在任意主题模板中只读访问订阅数据：

| 方法 | 说明 |
| --- | --- |
| `listAll()` | 列出全部未删除订阅 |
| `list(page, size)` | 分页读取，`page` 从 `1` 开始 |
| `get(name)` | 按 `metadata.name` 读取单条 |
| `count()` | 统计未删除订阅数量 |

字段、空结果与隐私边界见 [主题开发适配文档](dev/theme-api.md)。

## 开发

需要 Java 21+、Node.js >= 22.12、pnpm；使用 DevTools 时需要 Docker。

```bash
# 启用插件（默认端口 8092）
./gradlew haloServer

# 开发前端
cd console
pnpm install
pnpm dev

# 修改 Java 模型后重新生成前端 API Client
./gradlew generateApiClient
```

## 构建

```bash
./gradlew build
```

构建完成后，插件 jar 位于 `build/libs`。

## 许可证

[GPL-3.0](./LICENSE) © firefly
