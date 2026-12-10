<script setup lang="ts">
import type { Provider } from '@/api/generated'
import { IconAddCircle, VAlert, VButton, VEmpty, VLoading } from '@halo-dev/components'
import ProviderListItem from './ProviderListItem.vue'

defineProps<{
  providers: Provider[]
  selectedName: string
  loading: boolean
  error: string
}>()

const emit = defineEmits<{
  (event: 'select', name: string): void
  (event: 'create'): void
  (event: 'retry'): void
}>()
</script>

<template>
  <section class="provider-list" aria-label="供应商列表">
    <div class="provider-list__header">
      <div>
        <h2>供应商</h2>
        <p>共 {{ providers.length }} 个</p>
      </div>
      <VButton size="sm" type="secondary" @click="emit('create')">
        <template #icon>
          <IconAddCircle />
        </template>
        新增
      </VButton>
    </div>

    <div class="provider-list__body">
      <VLoading v-if="loading" />

      <VAlert
        v-else-if="error"
        class="provider-list__alert"
        type="error"
        title="供应商加载失败"
        :description="error"
        :closable="false"
      >
        <template #actions>
          <VButton size="sm" @click="emit('retry')">重试</VButton>
        </template>
      </VAlert>

      <VEmpty
        v-else-if="providers.length === 0"
        title="暂无供应商"
        message="新增供应商后即可管理订阅。"
      >
        <template #actions>
          <VButton type="secondary" @click="emit('create')">新增供应商</VButton>
        </template>
      </VEmpty>

      <div v-else class="provider-list__items">
        <ProviderListItem
          v-for="provider in providers"
          :key="provider.metadata.name"
          :provider="provider"
          :is-selected="selectedName === provider.metadata.name"
          @click="emit('select', provider.metadata.name)"
        />
      </div>
    </div>
  </section>
</template>

<style scoped>
.provider-list {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 18rem;
  overflow: hidden;
  border: 1px solid var(--ui-color-border);
  border-radius: var(--ui-radius-lg);
  background-color: var(--ui-color-surface);
  box-shadow: var(--ui-shadow-xs);
}

.provider-list__header {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  padding: 0.875rem 1rem;
  border-bottom: 1px solid var(--ui-color-border);
}

.provider-list__header h2 {
  margin: 0;
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
  font-weight: 600;
}

.provider-list__header p {
  margin: 0.25rem 0 0;
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.provider-list__body {
  flex: 1;
  min-height: 0;
  background-color: var(--ui-color-surface-hover-subtle);
}

.provider-list__alert {
  margin: 0.75rem;
}

.provider-list__items {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
  height: 100%;
  overflow-y: auto;
  padding: 0.5rem;
}
</style>
