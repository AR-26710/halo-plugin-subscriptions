<script setup lang="ts">
import { entitlementPeriodApiClient, planApiClient } from '@/api'
import { listPlans } from '@/api/console'
import type { Plan, Provider } from '@/api/generated'
import SettingsEditingModal from '@/components/settings/SettingsEditingModal.vue'
import { billingCycleLabel } from '@/domain/billing'
import { t } from '@/locales'
import {
  Dialog,
  IconAddCircle,
  Toast,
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
  VTag,
} from '@halo-dev/components'
import { onBeforeUnmount, ref, watch } from 'vue'

const props = defineProps<{
  provider: Provider
}>()

const emit = defineEmits<{
  (event: 'reload-references'): void
}>()

const plans = ref<Plan[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const loading = ref(false)
const loadError = ref('')
const modalVisible = ref(false)
const editing = ref<Plan>()
let latestRequest = 0

function planPrices(plan: Plan): string[] {
  const prices = plan.spec.prices || []
  if (prices.length === 0) {
    return [t('plan.fields.no_price')]
  }
  const currency = plan.spec.currency || 'CNY'
  return prices.map(
    (price) =>
      `${currency} ${price.standardPrice ?? t('common.state.not_recorded')} · ${billingCycleLabel(
        price.billingCycle,
        price.customInterval,
        price.customIntervalUnit,
      )}`,
  )
}

async function fetchPlans() {
  const request = ++latestRequest
  const providerName = props.provider.metadata.name
  loading.value = true
  loadError.value = ''
  try {
    const result = await listPlans({
      providerId: providerName,
      page: page.value,
      size: size.value,
    })
    if (request !== latestRequest) return
    plans.value = result.items
    total.value = result.total
    if (result.totalPages > 0 && page.value > result.totalPages) {
      page.value = result.totalPages
      void fetchPlans()
    }
  } catch {
    if (request === latestRequest) {
      plans.value = []
      total.value = 0
      loadError.value = t('plan.error.load_failed_retry')
    }
  } finally {
    if (request === latestRequest) loading.value = false
  }
}

function handlePageChange(value: number) {
  page.value = value
  void fetchPlans()
}

function handleSizeChange(value: number) {
  size.value = value
  page.value = 1
  void fetchPlans()
}

function openCreate() {
  editing.value = undefined
  modalVisible.value = true
}

function openEdit(plan: Plan) {
  editing.value = plan
  modalVisible.value = true
}

function closeModal() {
  modalVisible.value = false
  editing.value = undefined
}

async function handleSaved() {
  emit('reload-references')
  await fetchPlans()
}

async function handleDelete(plan: Plan) {
  let referenceCount = 0
  try {
    const { data } = await entitlementPeriodApiClient.listEntitlementPeriod({
      page: 1,
      size: 1,
      fieldSelector: [`spec.planId=${plan.metadata.name}`],
    })
    referenceCount = Math.max(data.total || 0, data.items?.length || 0)
  } catch {
    Toast.error(t('plan.error.entitlement_reference_check_failed'))
    return
  }

  if (referenceCount > 0) {
    Toast.error(
      t('plan.error.delete_blocked', {
        name: plan.spec.name,
        count: referenceCount,
      }),
    )
    return
  }

  Dialog.warning({
    title: t('plan.confirm.delete'),
    description: t('common.confirm.delete_irreversible', { name: plan.spec.name }),
    confirmType: 'danger',
    onConfirm: async () => {
      try {
        await planApiClient.deletePlan({ name: plan.metadata.name })
        Toast.success(t('plan.toast.deleted'))
        if (editing.value?.metadata.name === plan.metadata.name) {
          closeModal()
        }
        emit('reload-references')
        await fetchPlans()
      } catch {
        Toast.error(t('plan.error.delete_failed'))
      }
    },
  })
}

watch(
  () => props.provider.metadata.name,
  () => {
    plans.value = []
    total.value = 0
    page.value = 1
    closeModal()
    void fetchPlans()
  },
  { immediate: true },
)

onBeforeUnmount(() => {
  latestRequest++
})
</script>

<template>
  <VCard :body-class="['provider-plans-body']">
    <template #header>
      <div class="plans-header flex flex-wrap items-center justify-between gap-3 w-full">
        <div>
          <h3>{{ t('plan.noun') }}</h3>
          <p>{{ t('plan.list.count', { count: total }) }}</p>
        </div>
        <VButton size="sm" color="neutral" variant="solid" @click="openCreate">
          <template #icon>
            <IconAddCircle />
          </template>
          {{ t('plan.action.create') }}
        </VButton>
      </div>
    </template>

    <VLoading v-if="loading" />

    <VEmpty v-else-if="loadError" :title="t('plan.error.load_failed')" :message="loadError">
      <template #actions>
        <VButton @click="fetchPlans">{{ t('common.actions.retry') }}</VButton>
      </template>
    </VEmpty>

    <VEmpty v-else-if="total === 0" :title="t('plan.empty.title')" :message="t('plan.empty.description')">
      <template #actions>
        <VButton color="neutral" variant="solid" @click="openCreate">{{ t('plan.action.create') }}</VButton>
      </template>
    </VEmpty>

    <VEntityContainer v-else>
      <VEntity v-for="plan in plans" :key="plan.metadata.name">
        <template #start>
          <VEntityField
            :title="plan.spec.name"
            :description="plan.spec.description || planPrices(plan).join(' / ')"
            max-width="28rem"
            @click="openEdit(plan)"
          >
            <template #extra>
              <div class="plan-tags flex flex-wrap min-w-0">
                <VTag v-for="(price, index) in planPrices(plan)" :key="index" class="plan-price">
                  {{ price }}
                </VTag>
                <VTag v-if="plan.spec.isMembershipTier" class="plan-tier">{{ t('entitlement.fields.membership_tier') }}</VTag>
                <VTag v-if="plan.spec.isActive === false" class="plan-inactive">{{ t('common.state.inactive') }}</VTag>
              </div>
            </template>
          </VEntityField>
        </template>

        <template #dropdownItems>
          <VDropdownItem @click="openEdit(plan)">{{ t('common.actions.edit') }}</VDropdownItem>
          <VDropdownDivider />
          <VDropdownItem color="danger" @click="handleDelete(plan)">{{ t('common.actions.delete') }}</VDropdownItem>
        </template>
      </VEntity>
    </VEntityContainer>

    <template #footer>
      <div class="list-footer flex items-center justify-between gap-3">
        <span>{{ t('plan.list.total', { count: total }) }}</span>
        <VPagination
          :page="page"
          :size="size"
          :total="total"
          :size-options="[10, 20, 50]"
          :show-total="false"
          :size-label="t('common.pagination.count_per_page')"
          @update:page="handlePageChange"
          @update:size="handleSizeChange"
        />
      </div>
    </template>
  </VCard>

  <SettingsEditingModal
    v-if="modalVisible"
    :key="editing?.metadata.name || `new-plan-${provider.metadata.name}`"
    kind="Plan"
    :provider="provider"
    :resource="editing"
    @saved="handleSaved"
    @close="closeModal"
    @delete="editing && handleDelete(editing)"
  />
</template>

<style scoped>
:deep(.provider-plans-body) {
  padding: 0;
}

.plans-header {
  /* display: flex flex-wrap align-items justify-content gap width 已迁移至模板 flex flex-wrap items-center justify-between gap-3 w-full */
  padding: 0.75rem 1rem;
}

.plans-header h3 {
  margin: 0;
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
  font-weight: 600;
}

.plans-header p {
  margin: 0.25rem 0 0;
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.list-footer {
  /* display: flex align-items justify-content gap 已迁移至模板 flex items-center justify-between gap-3 */
  min-height: 2rem;
  color: var(--ui-color-foreground-muted);
  font-size: 0.75rem;
}

.plan-tags {
  /* display: flex flex-wrap min-width: 0 已迁移至模板 flex flex-wrap min-w-0 */
  gap: 0.375rem;
}

.plan-price {
  background-color: var(--ui-color-primary-soft);
  color: var(--ui-color-primary-strong);
}

.plan-tier {
  background-color: var(--ui-color-warning-soft);
  color: var(--ui-color-warning-strong);
}

.plan-inactive {
  background-color: var(--ui-color-surface-muted);
  color: var(--ui-color-foreground-muted);
}
</style>
