# CLAUDE.md

This file provides guidance when working with code in this repository.

## Project Overview

`plugin-subscriptions` is a Halo 2.0 plugin for recording and managing recurring paid subscriptions, their providers, accounts, plans, transactions, and entitlement periods. It consists of a Java/Spring WebFlux backend and a Vue 3 TypeScript frontend.

**Prerequisites:** Java 21, Node.js >= 22.12, pnpm 10, Docker (for the dev server).

## Common Commands

```bash
# Build backend and frontend
./gradlew build

# Start Halo dev container with the plugin loaded (requires Docker)
./gradlew haloServer

# Run backend tests
./gradlew test

# Regenerate the TypeScript API client (requires Docker)
./gradlew generateApiClient

# Generate grouped OpenAPI docs only
./gradlew generateOpenApiDocs

# Apply Java formatting
./gradlew spotlessApply
```

Frontend commands:

```bash
cd console
pnpm install
pnpm dev
pnpm build
pnpm lint
pnpm type-check
pnpm test:unit
```

## Architecture

### Backend (Java / Spring WebFlux)

The backend lives in `src/main/java/i/firefly/subscriptions` and follows the same layering as `plugin-moments`.

- **Plugin entry:** `SubscriptionsPlugin` extends `BasePlugin`, registers all extension schemes with indexes, runs legacy provider migration, expiration checks, and reminder polling.
- **Models:** all `@GVK` extension models and their `*Spec` classes live in the root package (`Subscription`, `Provider`, `Account`, `Plan`, `Transaction`, `EntitlementPeriod`, `Category`, `Model`, `BenefitType`, `PaymentMethod`, `Tag`). `SubscriptionReferences` is a read-side snapshot record.
- **Endpoints:** `SubscriptionConsoleEndpoint` implements `CustomEndpoint` at `console.api.subscription.plugin.firefly.i/v1alpha1`; `SubscriptionThemeRouter` registers the theme routes `/subscriptions` and `/subscriptions/{name}`; `SubscriptionPageModel` assembles template variables.
- **`finders/`:** `SubscriptionFinder` is the theme-facing Finder contract (`pluginSubscriptionsFinder`); `finders/impl/SubscriptionFinderImpl` implements it.
- **`service/`:** `SubscriptionConsoleService` (console aggregation/statistics), `EntitlementPeriodStatusService` (auto-expire), `ProviderMigrationService` (legacy migration).
- **`comment/`:** comment subject, reconciler, notification publisher, and notification subscription manager. Kept in a subpackage to avoid clashing with Halo's `run.halo.app.core.extension.notification.Subscription`.
- **`event/`, `notification/`, `common/`, `vo/`:** event definitions, reminder notifications, shared billing/currency rules, and public view objects.

Public contracts that must not change casually: `@GVK(group = "subscription.plugin.firefly.i")`, plugin name `plugin-subscriptions`, setting/config names, Finder name `pluginSubscriptionsFinder`, theme routes, and Console REST paths.

### Frontend (Vue 3 / TypeScript)

The frontend lives in `console/` and is bundled with Vite using `@halo-dev/ui-plugin-bundler-kit`.

- Entry: `console/src/index.ts` uses `definePlugin()` from `@halo-dev/ui-shared` to register routes, menus, and the `comment:subject-ref:create` extension point.
- API client: generated into `console/src/api/generated/`; do not hand-edit.
- Business logic: `domain/`, `utils/`, `composables/`, feature components under `components/`, route pages under `views/`.

## Code Style

- `.editorconfig` is authoritative: Java 4-space indent / 100 columns; frontend 2-space indent / 100 columns; LF line endings.
- Java formatting uses Spotless with Palantir Java Format. Run `./gradlew spotlessApply` after refactors.
- Prettier config is embedded in `console/package.json`.

## OpenAPI / Documentation

- Grouped OpenAPI output: `api-docs/openapi/v3_0/subscriptionApi.json`.
- Covers `/apis/subscription.plugin.firefly.i/v1alpha1/**` and `/apis/console.api.subscription.plugin.firefly.i/v1alpha1/**`.
- Developer docs live in `dev/`: `development.md`, `rest-api.md`, `theme-api.md`, `mcp-tools.md`.
