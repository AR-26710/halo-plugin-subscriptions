<script setup lang="ts">
import type { Provider } from '@/api/generated'
import { t } from '@/locales'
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
  <section class="provider-list flex flex-col" :aria-label="t('provider.list.title')">
    <div class="provider-list__header flex shrink-0 items-center justify-between gap-3">
      <div>
        <h2>{{ t('provider.noun') }}</h2>
        <p>{{ t('common.list.total', { count: providers.length }) }}</p>
      </div>
      <VButton size="sm" color="neutral" variant="solid" @click="emit('create')">
        <template #icon>
          <IconAddCircle />
        </template>
        {{ t('common.actions.add') }}
      </VButton>
    </div>

    <div class="provider-list__body flex-1 min-h-0">
      <VLoading v-if="loading" />

      <VAlert
        v-else-if="error"
        class="provider-list__alert"
        color="danger"
        :title="t('provider.error.load_failed')"
        :description="error"
        :closable="false"
      >
        <template #actions>
          <VButton size="sm" @click="emit('retry')">{{ t('common.actions.retry') }}</VButton>
        </template>
      </VAlert>

      <VEmpty
        v-else-if="providers.length === 0"
        :title="t('provider.empty.title')"
        :message="t('provider.empty.description')"
      >
        <template #actions>
          <VButton color="neutral" variant="solid" @click="emit('create')">{{ t('provider.action.create') }}</VButton>
        </template>
      </VEmpty>

      <div v-else class="provider-list__items flex flex-col gap-2 p-2">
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
  /* display: flex flex-direction: column 已迁移至模板 flex flex-col */
  height: 100%;
  min-height: 18rem;
  overflow: hidden;
  border: 1px solid var(--ui-color-border);
  border-radius: var(--ui-radius-lg);
  background-color: var(--ui-color-surface);
  box-shadow: var(--ui-shadow-xs);
}

.provider-list__header {
  /* display: flex flex-shrink align-items justify-content gap 已迁移至模板 flex shrink-0 items-center justify-between gap-3 */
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
  /* flex: 1 min-height: 0 已迁移至模板 flex-1 min-h-0 */
  background-color: var(--ui-color-surface-hover-subtle);
}

.provider-list__alert {
  margin: 0.75rem;
}

.provider-list__items {
  /* display: flex flex-direction gap padding 已迁移至模板 flex flex-col gap-2 p-2 */
  height: 100%;
  overflow-y: auto;
}
</style>
