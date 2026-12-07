<script setup lang="ts">
import type { Subscription } from '@/api/generated'
import PlatformIcon from '@/components/shared/PlatformIcon.vue'
import { accountLabel, planLabel, providerLabel } from '@/domain/references'
import type { ReferenceNameMaps } from '@/domain/references'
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
  ...(props.showProvider ? [{ key: 'provider', label: '提供商', value: providerName.value }] : []),
  ...(accountName.value ? [{ key: 'account', label: '账户', value: accountName.value }] : []),
])
</script>

<template>
  <VEntity>
    <template #start>
      <div class="entity-start">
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
      <div class="entity-end">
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
      <VDropdownItem @click="emit('view-detail', subscription)">详情</VDropdownItem>
      <VDropdownItem @click="emit('edit', subscription)">编辑</VDropdownItem>
      <VDropdownDivider />
      <VDropdownItem type="danger" @click="emit('delete', subscription)">删除</VDropdownItem>
    </template>
  </VEntity>
</template>

<style scoped>
.entity-start {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  min-width: 0;
}

.entity-end {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 0.5rem 0.75rem;
}

.detail-field {
  flex: 1 0 6rem;
  min-width: 0;
  max-width: 10rem;
}
</style>
