# 开发环境搭建

## 环境依赖

1. Java 21
2. Node.js >= 22.12
3. pnpm 10
4. Docker（使用 DevTools 启动 Halo 时需要）

## 启动开发容器

```bash
# macOS / Linux
./gradlew haloServer

# Windows
./gradlew.bat haloServer
```

该命令会创建 Halo Docker 容器并加载当前插件，详见 <https://docs.halo.run/developer-guide/plugin/basics/devtools>。

## 前端开发

```bash
cd console

pnpm install
pnpm dev          # 开发监听模式
pnpm build        # 生产构建
pnpm lint         # oxlint + eslint
pnpm type-check   # vue-tsc
pnpm test:unit    # vitest
```

## 重新生成 API 客户端

后端 Endpoint、DTO 或 Extension 字段变更后，需要重新生成 TypeScript API 客户端：

```bash
./gradlew generateApiClient
```

生成的文件位于 `console/src/api/generated/`，**请勿手动编辑**。该任务依赖 Docker 启动 Halo；仅生成 OpenAPI 文档时可使用：

```bash
./gradlew generateOpenApiDocs
```

分组后的 OpenAPI 文档输出到 `api-docs/openapi/v3_0/subscriptionApi.json`。

## 运行测试

```bash
./gradlew test
```

## 源码运行 Halo（方式 2）

> 此方式需要使用源码运行 Halo

编译插件：

```bash
# macOS / Linux
./gradlew build

# Windows
./gradlew.bat build
```

修改 Halo 配置文件：

```yaml
halo:
    plugin:
        runtime-mode: development
        fixedPluginPath:
            - "/path/to/plugin-subscriptions"
```

最后重启 Halo 项目即可。
