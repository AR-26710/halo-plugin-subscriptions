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
  keyword.value.trim() ? `找到 ${props.total} 项` : `共 ${props.total} 项`,
)

function handleTabChange(value: string | number) {
  emit('select-kind', String(value) as SettingsKind)
}
</script>

<template>
  <div class="settings-page">
    <VCard :body-class="['settings-list-body']">
      <template #header>
        <div class="settings-header">
          <div class="tabs-wrapper">
            <VTabbar
              :active-id="kind"
              :items="RESOURCE_TABS"
              type="pills"
              @change="handleTabChange"
            />
          </div>
          <div class="list-heading">
            <span class="list-title">{{ activeConfig.label }}</span>
            <span class="result-count">{{ resultText }}</span>
          </div>
          <div class="toolbar">
            <div class="search-field">
              <SearchInput
                v-model="keyword"
                :placeholder="`搜索${activeConfig.label}名称或业务 ID`"
              />
            </div>
            <VButton type="secondary" :disabled="loading || Boolean(error)" @click="emit('create')">
              新增{{ activeConfig.label }}
            </VButton>
            <button
              type="button"
              class="refresh-button"
              aria-label="刷新配置列表"
              title="刷新"
              @click="emit('refresh')"
            >
              <IconRefreshLine :class="{ 'is-refreshing': loading }" />
            </button>
          </div>
        </div>
      </template>

      <VLoading v-if="loading" />

      <div v-else-if="error" class="settings-alert">
        <VAlert type="error" title="配置加载失败" :description="error" :closable="false">
          <template #actions>
            <VButton size="sm" @click="emit('refresh')">重试</VButton>
          </template>
        </VAlert>
      </div>

      <VEmpty
        v-else-if="resources.length === 0"
        :title="total === 0 ? `暂无${activeConfig.label}` : '没有匹配的配置'"
        :message="total === 0 ? activeConfig.emptyMessage : '请尝试更换关键词，或清空搜索条件。'"
      >
        <template #actions>
          <VButton v-if="total === 0" type="secondary" @click="emit('create')">
            新增{{ activeConfig.label }}
          </VButton>
          <VButton v-else @click="keyword = ''">清空搜索</VButton>
        </template>
      </VEmpty>

      <VEntityContainer v-else>
        <VEntity v-for="resource in resources" :key="resource.metadata.name">
          <template #start>
            <div class="entity-start">
              <div class="icon-wrapper">
                <PlatformIcon :image="resourceIconImage(resource)" :size="40" />
              </div>
              <VEntityField
                :title="resourceDisplayName(resource)"
                :description="resourceDescription(resource)"
                max-width="28rem"
                @click="emit('edit', resource)"
              >
                <template #extra>
                  <div class="resource-tags">
                    <VTag v-if="resourceHidden(resource)" class="hidden-badge">已隐藏</VTag>
                    <VTag v-if="resourceInactive(resource)" class="inactive-badge">已停用</VTag>
                  </div>
                </template>
              </VEntityField>
            </div>
          </template>

          <template #dropdownItems>
            <VDropdownItem @click="emit('edit', resource)">编辑</VDropdownItem>
            <VDropdownDivider />
            <VDropdownItem type="danger" @click="emit('delete', resource)">删除</VDropdownItem>
          </template>
        </VEntity>
      </VEntityContainer>

      <template #footer>
        <div class="list-footer">
          <span>{{ resultText }}</span>
          <VPagination
            :page="page"
            :size="size"
            :total="total"
            :size-options="[10, 20, 50]"
            :show-total="false"
            size-label="项 / 页"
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
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  padding: 0.5rem;
}

:deep(.settings-list-body) {
  padding: 0;
}

.settings-header {
  width: 100%;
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
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  margin-bottom: 0.75rem;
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
  display: flex;
  align-items: center;
  gap: 0.75rem;
}

.search-field {
  flex: 1;
  min-width: 0;
}

.refresh-button {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  padding: 0.25rem;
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
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  min-height: 2.25rem;
  font-size: 0.875rem;
}

@keyframes settings-spin {
  to {
    transform: rotate(360deg);
  }
}

.entity-start {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  min-width: 0;
}

.icon-wrapper {
  flex-shrink: 0;
}

.resource-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 0.375rem;
  min-width: 0;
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
