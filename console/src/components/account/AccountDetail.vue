<script setup lang="ts">
import type { Account } from '@/api/generated'
import type { Provider } from '@/api/generated'
import AccountAvatar from './AccountAvatar.vue'
import { providerLabel } from '@/domain/references'
import { t } from '@/locales'
import { VButton, VCard } from '@halo-dev/components'
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    account: Account
    providers: Provider[]
    deleting: boolean
  }>(),
  { deleting: false },
)

const emit = defineEmits<{
  (event: 'edit', account: Account): void
  (event: 'delete', account: Account): void
}>()

const providerNameMap = computed(() => {
  const map = new Map<string, string>()
  for (const p of props.providers) {
    map.set(p.metadata.name, p.spec.displayName)
  }
  return map
})

const providerDisplayName = computed(() =>
  providerLabel(providerNameMap.value, props.account.spec.providerId),
)

const tags = computed(() => props.account.spec.tags ?? [])

const hasBasicInfo = computed(
  () =>
    Boolean(props.account.spec.accountIdentifier) ||
    Boolean(props.account.spec.profileUrl) ||
    Boolean(props.account.spec.description),
)
</script>

<template>
  <VCard :body-class="['account-detail-body']">
    <template #header>
      <div class="account-detail__header flex flex-wrap items-center justify-between gap-3 w-full">
        <div>
          <h2>{{ t('nav.account_detail') }}</h2>
        </div>
        <div class="account-detail__actions flex flex-wrap gap-2">
          <VButton size="sm" :disabled="deleting" @click="emit('edit', account)">
            {{ t('common.actions.edit') }}
          </VButton>
          <VButton
            size="sm"
            color="danger" variant="ghost"
            :loading="deleting"
            :disabled="deleting"
            @click="emit('delete', account)"
          >
            {{ t('common.actions.delete') }}
          </VButton>
        </div>
      </div>
    </template>

    <div class="account-summary flex items-start gap-4 p-4">
      <AccountAvatar :image="account.spec.avatarImage" :size="56" />
      <div class="account-summary__content flex-1 min-w-0">
        <h3>{{ account.spec.name }}</h3>
        <span class="account-summary__provider" v-if="account.spec.providerId">
          <span class="account-summary__provider-label">{{ t('account.detail.provider') }}</span>
          {{ providerDisplayName }}
        </span>
        <p v-if="account.spec.description" class="account-summary__description">
          {{ account.spec.description }}
        </p>
      </div>
    </div>
  </VCard>

  <VCard>
    <h3 class="section-title">{{ t('account.detail.basic_info') }}</h3>
    <dl class="info-grid grid gap-3 m-0">
      <div class="flex flex-col">
        <dt>{{ t('account.fields.identifier') }}</dt>
        <dd>{{ account.spec.accountIdentifier || t('common.not_set') }}</dd>
      </div>
      <div class="flex flex-col">
        <dt>{{ t('account.fields.profile_url') }}</dt>
        <dd>
          <a
            v-if="account.spec.profileUrl"
            :href="account.spec.profileUrl"
            target="_blank"
            rel="noopener noreferrer"
          >
            {{ account.spec.profileUrl }}
          </a>
          <span v-else>{{ t('common.not_set') }}</span>
        </dd>
      </div>
      <div class="flex flex-col">
        <dt>{{ t('account.fields.default_payment_method') }}</dt>
        <dd>{{ account.spec.defaultPaymentMethod || t('common.not_set') }}</dd>
      </div>
      <div class="flex flex-col">
        <dt>{{ t('account.fields.default_payment_account') }}</dt>
        <dd>{{ account.spec.defaultPaymentAccount || t('common.not_set') }}</dd>
      </div>
      <div class="flex flex-col">
        <dt>{{ t('account.fields.default_currency') }}</dt>
        <dd>{{ account.spec.defaultCurrency || 'CNY' }}</dd>
      </div>
    </dl>
    <div v-if="tags.length > 0" class="tags-section">
      <dt>{{ t('resource.tag') }}</dt>
      <dd class="tags-list flex flex-wrap m-0">
        <span v-for="tag in tags" :key="tag" class="tag-chip">{{ tag }}</span>
      </dd>
    </div>
    <div v-if="account.spec.notes" class="notes-section">
      <dt>{{ t('common.fields.notes') }}</dt>
      <dd class="notes-content">{{ account.spec.notes }}</dd>
    </div>
    <p v-if="!hasBasicInfo && tags.length === 0 && !account.spec.notes" class="empty-hint">
      {{ t('account.detail.empty') }}
    </p>
  </VCard>
</template>

<style scoped>
:deep(.account-detail-body) {
  padding: 0;
}

.account-detail__header {
  /* display: flex flex-wrap align-items justify-content gap width 已迁移至模板 flex flex-wrap items-center justify-between gap-3 w-full */
  padding: 0.75rem 1rem;
}

.account-detail__header h2 {
  margin: 0;
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
  font-weight: 600;
}

.account-detail__actions {
  /* display: flex flex-wrap gap 已迁移至模板 flex flex-wrap gap-2 */
}

.account-summary {
  /* display: flex align-items gap padding 已迁移至模板 flex items-start gap-4 p-4 */
}

.account-summary__avatar {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  width: 3.5rem;
  height: 3.5rem;
  border-radius: var(--ui-radius-3xl);
  background: var(--ui-color-primary);
  color: var(--ui-color-primary-foreground);
  font-size: 1.25rem;
  font-weight: 600;
}

.account-summary__content {
  /* flex: 1 min-width 已迁移至模板 flex-1 min-w-0 */
}

.account-summary__content h3 {
  margin: 0;
  color: var(--ui-color-foreground);
  font-size: 1rem;
  font-weight: 600;
  overflow-wrap: anywhere;
}

.account-summary__provider {
  display: inline-block;
  margin-top: 0.25rem;
  color: var(--ui-color-foreground-muted);
  font-size: 0.8125rem;
}

.account-summary__provider-label {
  color: var(--ui-color-foreground-subtle);
}

.account-summary__description {
  margin: 0.5rem 0 0;
  color: var(--ui-color-foreground-secondary);
  font-size: 0.875rem;
  white-space: pre-wrap;
}

.section-title {
  margin: 0 0 0.75rem;
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
  font-weight: 600;
}

.info-grid {
  /* display: grid gap margin 已迁移至模板 grid gap-3 m-0 */
  grid-template-columns: minmax(0, 1fr);
}

.info-grid div {
  /* display: flex flex-direction 已迁移至模板 flex flex-col */
  gap: 0.125rem;
}

.info-grid dt {
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.info-grid dd {
  margin: 0;
  color: var(--ui-color-foreground-secondary);
  font-size: 0.875rem;
  overflow-wrap: anywhere;
}

.info-grid dd a {
  color: var(--ui-color-link);
  text-decoration: none;
}

.info-grid dd a:hover {
  text-decoration: underline;
}

.tags-section,
.notes-section {
  margin-top: 1rem;
}

.tags-section dt,
.notes-section dt {
  margin-bottom: 0.375rem;
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.tags-list {
  /* display: flex flex-wrap margin 已迁移至模板 flex flex-wrap m-0 */
  gap: 0.375rem;
}

.tag-chip {
  padding: 0.125rem 0.625rem;
  border-radius: var(--ui-radius-3xl);
  background-color: var(--ui-color-primary-soft);
  color: var(--ui-color-primary-strong);
  font-size: 0.75rem;
}

.notes-content {
  margin: 0;
  padding: 0.625rem 0.75rem;
  border-radius: var(--ui-radius-md);
  background-color: var(--ui-color-surface-hover-subtle);
  color: var(--ui-color-foreground-secondary);
  font-size: 0.875rem;
  white-space: pre-wrap;
}

.empty-hint {
  margin: 0;
  color: var(--ui-color-foreground-subtle);
  font-size: 0.8125rem;
}

@media (min-width: 48rem) {
  .info-grid {
    grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  }
}
</style>
