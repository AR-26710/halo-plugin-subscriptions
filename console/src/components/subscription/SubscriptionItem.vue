<script setup lang="ts">
import type { Subscription } from '@/api/generated'
import PlatformIcon from '@/components/shared/PlatformIcon.vue'
import { accountLabel, planLabel, providerLabel } from '@/domain/references'
import type { ReferenceNameMaps } from '@/domain/references'
import { t } from '@/locales'
import { VDropdownDivider, VDropdownItem, VEntity, VEntityField } from '@halo-dev/components'
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    subscription: Subscription
    names: ReferenceNameMaps
    readonly?: boolean
    showProvider?: boolean
  }>(),
  { readonly: false, showProvider: true },
)

const emit = defineEmits<{
  (event: 'edit', subscription: Subscription): void
  (event: 'delete', subscription: Subscription): void
  (event: 'view-detail', subscription: Subscription): void
}>()

const providerName = computed(() =>
  providerLabel(
    props.names.providers,
    props.subscription.spec.providerId,
    props.subscription.spec.provider,
    '—',
  ),
)
const accountName = computed(() =>
  accountLabel(props.names.accounts, props.subscription.spec.accountId, null),
)
const planName = computed(() =>
  planLabel(
    props.names.plans,
    props.subscription.spec.planId,
    props.subscription.metadata.name,
  ),
)
const detailFields = computed(() => [
  ...(props.showProvider
    ? [{ key: 'provider', label: t('subscription.fields.provider'), value: providerName.value }]
    : []),
  ...(accountName.value ? [{ key: 'account', label: t('common.fields.account'), value: accountName.value }] : []),
])
</script>

<template>
  <VEntity>
    <template #start>
      <div class="entity-start flex items-center gap-3 min-w-0">
        <PlatformIcon
          v-if="subscription.spec.iconImage"
          :image="subscription.spec.iconImage"
          :size="36"
        />
        <VEntityField
          :title="planName"
          :description="showProvider ? providerName : undefined"
          max-width="24rem"
          @click="emit('view-detail', subscription)"
        />
      </div>
    </template>

    <template #end>
      <div class="entity-end flex flex-wrap items-center justify-end">
        <VEntityField
          v-for="field in detailFields"
          :key="field.key"
          :title="field.value"
          :description="field.label"
          class="detail-field"
        />
      </div>
    </template>

    <template v-if="!readonly" #dropdownItems>
      <VDropdownItem @click="emit('view-detail', subscription)">{{ t('common.fields.details') }}</VDropdownItem>
      <VDropdownItem @click="emit('edit', subscription)">{{ t('common.actions.edit') }}</VDropdownItem>
      <VDropdownDivider />
      <VDropdownItem color="danger" @click="emit('delete', subscription)">
        {{ t('common.actions.delete') }}
      </VDropdownItem>
    </template>
  </VEntity>
</template>

<style scoped>
/* flex items-center gap-3 min-w-0 已迁移至模板 */
.entity-start {
}

/* flex flex-wrap items-center justify-end 已迁移至模板 */
.entity-end {
  gap: 0.5rem 0.75rem; /* 非 Tailwind scale 值 */
}

.detail-field {
  flex: 1 0 6rem;
  min-width: 0;
  max-width: 10rem;
}
</style>
