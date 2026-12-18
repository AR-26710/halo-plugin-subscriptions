<script setup lang="ts">
import { entitlementPeriodApiClient, planApiClient } from '@/api'
import { listPlans } from '@/api/console'
import type { Plan, Provider } from '@/api/generated'
import SettingsEditingModal from '@/components/settings/SettingsEditingModal.vue'
import { billingCycleLabel } from '@/domain/billing'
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
    return ['价格未记录']
  }
  const currency = plan.spec.currency || 'CNY'
  return prices.map(
    (price) =>
      `${currency} ${price.standardPrice ?? '未记录'} · ${billingCycleLabel(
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
      loadError.value = '当前供应商的套餐模板加载失败，请重试。'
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
    Toast.error('权益周期引用检查失败，未执行删除，请稍后重试。')
    return
  }

  if (referenceCount > 0) {
    Toast.error(
      `套餐模板「${plan.spec.name}」仍被 ${referenceCount} 个权益周期引用，无法删除。请先调整相关权益周期。`,
    )
    return
  }

  Dialog.warning({
    title: '确认删除套餐模板？',
    description: `删除「${plan.spec.name}」后将无法恢复。`,
    confirmType: 'danger',
    onConfirm: async () => {
      try {
        await planApiClient.deletePlan({ name: plan.metadata.name })
        Toast.success('套餐模板已删除')
        if (editing.value?.metadata.name === plan.metadata.name) {
          closeModal()
        }
        emit('reload-references')
        await fetchPlans()
      } catch {
        Toast.error('套餐模板删除失败，请重试。')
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
          <h3>套餐模板</h3>
          <p>当前供应商下共 {{ total }} 个套餐模板</p>
        </div>
        <VButton size="sm" color="neutral" variant="solid" @click="openCreate">
          <template #icon>
            <IconAddCircle />
          </template>
          新增套餐模板
        </VButton>
      </div>
    </template>

    <VLoading v-if="loading" />

    <VEmpty v-else-if="loadError" title="套餐模板加载失败" :message="loadError">
      <template #actions>
        <VButton @click="fetchPlans">重试</VButton>
      </template>
    </VEmpty>

    <VEmpty v-else-if="total === 0" title="暂无套餐模板" message="为该供应商新增第一个套餐模板。">
      <template #actions>
        <VButton color="neutral" variant="solid" @click="openCreate">新增套餐模板</VButton>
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
                <VTag v-if="plan.spec.isMembershipTier" class="plan-tier">会员等级</VTag>
                <VTag v-if="plan.spec.isActive === false" class="plan-inactive">已停用</VTag>
              </div>
            </template>
          </VEntityField>
        </template>

        <template #dropdownItems>
          <VDropdownItem @click="openEdit(plan)">编辑</VDropdownItem>
          <VDropdownDivider />
          <VDropdownItem color="danger" @click="handleDelete(plan)">删除</VDropdownItem>
        </template>
      </VEntity>
    </VEntityContainer>

    <template #footer>
      <div class="list-footer flex items-center justify-between gap-3">
        <span>共 {{ total }} 个套餐模板</span>
        <VPagination
          :page="page"
          :size="size"
          :total="total"
          :size-options="[10, 20, 50]"
          :show-total="false"
          size-label="个 / 页"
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
