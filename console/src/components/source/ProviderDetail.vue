<script setup lang="ts">
import type { Account, Provider } from '@/api/generated'
import ProviderAccountList from '@/components/account/ProviderAccountList.vue'
import PlatformIcon from '@/components/shared/PlatformIcon.vue'
import SegmentedTabs, { type Tab } from '@/components/shared/SegmentedTabs.vue'
import { t } from '@/locales'
import { VButton, VCard } from '@halo-dev/components'
import { ref } from 'vue'
import ProviderPlanList from './ProviderPlanList.vue'

withDefaults(
  defineProps<{
    provider: Provider
    deleting: boolean
    accounts: Account[]
    loading?: boolean
    error?: string
  }>(),
  { loading: false, error: '' },
)

const emit = defineEmits<{
  (event: 'edit', provider: Provider): void
  (event: 'delete', provider: Provider): void
  (event: 'reload-references'): void
  (event: 'retry-references'): void
}>()

const tabs: Tab[] = [
  { get label() { return t('account.noun') }, value: 'accounts' },
  { get label() { return t('plan.noun') }, value: 'plans' },
]
const activeTab = ref('accounts')
</script>

<template>
  <VCard :body-class="['provider-detail-body']">
    <template #header>
      <div class="provider-detail__header flex flex-wrap items-center justify-between gap-3 w-full">
        <div>
          <h2>{{ t('provider.detail.title') }}</h2>
        </div>
        <div class="provider-detail__actions flex flex-wrap gap-2">
          <VButton size="sm" :disabled="deleting" @click="emit('edit', provider)">{{ t('common.actions.edit') }}</VButton>
          <VButton
            size="sm"
            color="danger" variant="ghost"
            :loading="deleting"
            :disabled="deleting"
            @click="emit('delete', provider)"
          >
            {{ t('common.actions.delete') }}
          </VButton>
        </div>
      </div>
    </template>

    <div class="provider-summary flex items-start gap-4 p-4">
      <PlatformIcon :image="provider.spec.iconImage" :size="56" />
      <div class="provider-summary__content flex-1 min-w-0">
        <h3>{{ provider.spec.displayName }}</h3>
        <dl class="provider-summary__fields grid gap-3 m-0">
          <div>
            <dt>{{ t('provider.fields.website') }}</dt>
            <dd>
              <a
                v-if="provider.spec.website"
                :href="provider.spec.website"
                target="_blank"
                rel="noopener noreferrer"
              >
                {{ provider.spec.website }}
              </a>
              <span v-else>{{ t('common.not_set') }}</span>
            </dd>
          </div>
          <div>
            <dt>{{ t('common.fields.description') }}</dt>
            <dd class="provider-summary__description">
              {{ provider.spec.description || t('common.not_set') }}
            </dd>
          </div>
        </dl>
      </div>
    </div>
  </VCard>

  <div class="provider-detail__tabs flex min-w-0">
    <SegmentedTabs v-model="activeTab" :tabs="tabs" :aria-label="t('provider.tabs.label')" />
  </div>

  <ProviderAccountList
    v-if="activeTab === 'accounts'"
    :provider="provider"
    :accounts="accounts"
    :loading="loading"
    :error="error"
    @reload-references="emit('reload-references')"
    @retry-references="emit('retry-references')"
  />

  <ProviderPlanList v-else :provider="provider" @reload-references="emit('reload-references')" />
</template>

<style scoped>
:deep(.provider-detail-body) {
  padding: 0;
}

.provider-detail__header {
  /* display: flex flex-wrap align-items justify-content gap width 已迁移至模板 flex flex-wrap items-center justify-between gap-3 w-full */
  padding: 0.75rem 1rem;
}

.provider-detail__header h2 {
  margin: 0;
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
  font-weight: 600;
}

.provider-detail__actions {
  /* display: flex flex-wrap gap 已迁移至模板 flex flex-wrap gap-2 */
}

.provider-detail__tabs {
  /* display: flex min-width: 0 已迁移至模板 flex min-w-0 */
}

.provider-summary {
  /* display: flex align-items gap padding 已迁移至模板 flex items-start gap-4 p-4 */
}

.provider-summary__content {
  /* flex: 1 min-width: 0 已迁移至模板 flex-1 min-w-0 */
}

.provider-summary__content h3 {
  margin: 0 0 0.75rem;
  color: var(--ui-color-foreground);
  font-size: 1rem;
  font-weight: 600;
  overflow-wrap: anywhere;
}

.provider-summary__fields {
  /* display: grid gap margin 已迁移至模板 grid gap-3 m-0 */
  grid-template-columns: minmax(0, 1fr);
}

.provider-summary__fields dt {
  margin-bottom: 0.25rem;
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.provider-summary__fields dd {
  margin: 0;
  color: var(--ui-color-foreground-secondary);
  font-size: 0.875rem;
  overflow-wrap: anywhere;
}

.provider-summary__fields a {
  color: var(--ui-color-link);
  text-decoration: none;
}

.provider-summary__fields a:hover {
  text-decoration: underline;
}

.provider-summary__description {
  white-space: pre-wrap;
}

@media (min-width: 48rem) {
  .provider-summary__fields {
    grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  }
}
</style>
