<script setup lang="ts">
import PlatformIcon from '@/components/shared/PlatformIcon.vue'
import {
  RESOURCE_CONFIGS,
  RESOURCE_TABS,
  resourceDescription,
  resourceDisplayName,
  resourceHidden,
  resourceIconImage,
  resourceInactive,
} from '@/domain/settings'
import type { Resource, SettingsKind } from '@/domain/settings'
import { t } from '@/locales'
import {
  IconRefreshLine,
  VAlert,
  VButton,
  VCard,
  VDropdownDivider,
  VDropdownItem,
  VEmpty,
  VEntity,
  VEntityContainer,
  VEntityField,
  VLoading,
  VPagination,
  VTabbar,
  VTag,
} from '@halo-dev/components'
import { computed } from 'vue'

const props = defineProps<{
  kind: SettingsKind
  resources: Resource[]
  total: number
  page: number
  size: number
  loading: boolean
  error: string
}>()

const keyword = defineModel<string>('keyword', { default: '' })

const emit = defineEmits<{
  (event: 'select-kind', kind: SettingsKind): void
  (event: 'refresh'): void
  (event: 'create'): void
  (event: 'edit', resource: Resource): void
  (event: 'delete', resource: Resource): void
  (event: 'update:page', value: number): void
  (event: 'update:size', value: number): void
}>()

const activeConfig = computed(() => RESOURCE_CONFIGS[props.kind])

const resultText = computed(() =>
  keyword.value.trim()
    ? t('settings.list.found', { count: props.total })
    : t('settings.list.total', { count: props.total }),
)

function handleTabChange(value: string | number) {
  emit('select-kind', String(value) as SettingsKind)
}
</script>

<template>
  <div class="settings-page flex flex-col gap-3 p-2">
    <VCard :body-class="['settings-list-body']">
      <template #header>
        <div class="settings-header w-full">
          <div class="tabs-wrapper">
            <VTabbar
              :active-id="kind"
              :items="RESOURCE_TABS"
              type="pills"
              @change="handleTabChange"
            />
          </div>
          <div class="list-heading flex flex-col gap-1 mb-3">
            <span class="list-title">{{ activeConfig.label }}</span>
            <span class="result-count">{{ resultText }}</span>
          </div>
          <div class="toolbar flex items-center gap-3">
            <div class="search-field flex-1 min-w-0">
              <SearchInput
                v-model="keyword"
                :placeholder="t('settings.list.search_placeholder', { label: activeConfig.label })"
              />
            </div>
            <VButton color="neutral" variant="solid" :disabled="loading || Boolean(error)" @click="emit('create')">
              {{ t('settings.action.create', { label: activeConfig.label }) }}
            </VButton>
            <button
              type="button"
              class="refresh-button inline-flex shrink-0 items-center justify-center p-1"
              :aria-label="t('settings.list.refresh')"
              :title="t('common.actions.refresh')"
              @click="emit('refresh')"
            >
              <IconRefreshLine :class="{ 'is-refreshing': loading }" />
            </button>
          </div>
        </div>
      </template>

      <VLoading v-if="loading" />

      <div v-else-if="error" class="settings-alert">
        <VAlert color="danger" :title="t('settings.error.load_failed_generic')" :description="error" :closable="false">
          <template #actions>
            <VButton size="sm" @click="emit('refresh')">{{ t('common.actions.retry') }}</VButton>
          </template>
        </VAlert>
      </div>

      <VEmpty
        v-else-if="resources.length === 0"
        :title="total === 0 ? t('settings.empty.title', { label: activeConfig.label }) : t('settings.empty.no_match')"
        :message="total === 0 ? activeConfig.emptyMessage : t('settings.empty.no_match_help')"
      >
        <template #actions>
          <VButton v-if="total === 0" color="neutral" variant="solid" @click="emit('create')">
            {{ t('settings.action.create', { label: activeConfig.label }) }}
          </VButton>
          <VButton v-else @click="keyword = ''">{{ t('settings.action.clear_search') }}</VButton>
        </template>
      </VEmpty>

      <VEntityContainer v-else>
        <VEntity v-for="resource in resources" :key="resource.metadata.name">
          <template #start>
            <div class="entity-start flex items-center gap-3 min-w-0">
              <div class="icon-wrapper shrink-0">
                <PlatformIcon :image="resourceIconImage(resource)" :size="40" />
              </div>
              <VEntityField
                :title="resourceDisplayName(resource)"
                :description="resourceDescription(resource)"
                max-width="28rem"
                @click="emit('edit', resource)"
              >
                <template #extra>
                  <div class="resource-tags flex flex-wrap min-w-0">
                    <VTag v-if="resourceHidden(resource)" class="hidden-badge">{{ t('common.state.hidden') }}</VTag>
                    <VTag v-if="resourceInactive(resource)" class="inactive-badge">{{ t('common.state.inactive') }}</VTag>
                  </div>
                </template>
              </VEntityField>
            </div>
          </template>

          <template #dropdownItems>
            <VDropdownItem @click="emit('edit', resource)">{{ t('common.actions.edit') }}</VDropdownItem>
            <VDropdownDivider />
            <VDropdownItem color="danger" @click="emit('delete', resource)">{{ t('common.actions.delete') }}</VDropdownItem>
          </template>
        </VEntity>
      </VEntityContainer>

      <template #footer>
        <div class="list-footer flex items-center justify-between gap-3">
          <span>{{ resultText }}</span>
          <VPagination
            :page="page"
            :size="size"
            :total="total"
            :size-options="[10, 20, 50]"
            :show-total="false"
            :size-label="t('common.pagination.entries_per_page')"
            @update:page="emit('update:page', $event)"
            @update:size="emit('update:size', $event)"
          />
        </div>
      </template>
    </VCard>
  </div>
</template>

<style scoped>
.settings-page {
  /* display: flex flex-direction gap padding 已迁移至模板 flex flex-col gap-3 p-2 */
}

:deep(.settings-list-body) {
  padding: 0;
}

.settings-header {
  /* width: 100% 已迁移至模板 w-full */
  padding: 0.75rem 1rem;
  background-color: var(--ui-color-surface);
}

.tabs-wrapper {
  overflow-x: auto;
  margin-bottom: 0.75rem;
  padding-bottom: 0.75rem;
  border-bottom: 1px solid var(--ui-color-border);
}

.list-heading {
  /* display: flex flex-direction gap margin-bottom 已迁移至模板 flex flex-col gap-1 mb-3 */
}

.list-title {
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
  font-weight: 600;
}

.result-count,
.list-footer {
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.toolbar {
  /* display: flex align-items gap 已迁移至模板 flex items-center gap-3 */
}

.search-field {
  /* flex: 1 min-width: 0 已迁移至模板 flex-1 min-w-0 */
}

.refresh-button {
  /* display: inline-flex flex-shrink align-items justify-content padding 已迁移至模板 inline-flex shrink-0 items-center justify-center p-1 */
  border: 0;
  border-radius: var(--ui-radius-xs);
  background: transparent;
  color: var(--ui-color-foreground-secondary);
  cursor: pointer;
}

.refresh-button:hover {
  background-color: var(--ui-color-border);
  color: var(--ui-color-foreground);
}

.refresh-button svg {
  width: 1rem;
  height: 1rem;
}

.is-refreshing {
  animation: settings-spin 1s linear infinite;
}

.settings-alert {
  padding: 0.75rem 1rem 0;
}

.list-footer {
  /* display: flex align-items justify-content gap 已迁移至模板 flex items-center justify-between gap-3 */
  min-height: 2.25rem;
  font-size: 0.875rem;
}

@keyframes settings-spin {
  to {
    transform: rotate(360deg);
  }
}

.entity-start {
  /* display: flex align-items gap min-width 已迁移至模板 flex items-center gap-3 min-w-0 */
}

.icon-wrapper {
  /* flex-shrink: 0 已迁移至模板 shrink-0 */
}

.resource-tags {
  /* display: flex flex-wrap min-width 已迁移至模板 flex flex-wrap min-w-0 */
  gap: 0.375rem;
}

.hidden-badge,
.inactive-badge {
  white-space: nowrap;
}

.hidden-badge {
  background-color: var(--ui-color-warning-soft);
  color: var(--ui-color-warning-strong);
}

.inactive-badge {
  background-color: var(--ui-color-surface-muted);
  color: var(--ui-color-foreground-muted);
}

@media (max-width: 40rem) {
  .toolbar {
    align-items: stretch;
    flex-direction: column;
  }

  .search-field {
    width: 100%;
  }

  .refresh-button {
    align-self: flex-end;
  }
}
</style>
