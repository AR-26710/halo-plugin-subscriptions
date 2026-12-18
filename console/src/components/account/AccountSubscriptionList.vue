<script setup lang="ts">
import { subscriptionApiClient } from '@/api'
import { getUsedPlanIds, listSubscriptions } from '@/api/console'
import type { Account, Provider, Subscription } from '@/api/generated'
import SubscriptionEditingModal from '@/components/subscription/SubscriptionEditingModal.vue'
import SubscriptionItem from '@/components/subscription/SubscriptionItem.vue'
import { planLabel } from '@/domain/references'
import type { ReferenceNameMaps, SubscriptionReferences } from '@/domain/references'
import {
  Dialog,
  IconAddCircle,
  Toast,
  VButton,
  VCard,
  VEmpty,
  VEntityContainer,
  VLoading,
  VPagination,
} from '@halo-dev/components'
import { ref, watch } from 'vue'
import { useRouter } from 'vue-router'

const props = withDefaults(
  defineProps<{
    account: Account
    provider?: Provider
    references: SubscriptionReferences
    names: ReferenceNameMaps
    referencesLoading?: boolean
    referencesError?: string
  }>(),
  { referencesLoading: false, referencesError: '' },
)

const emit = defineEmits<{
  (event: 'reload-references'): void
  (event: 'retry-references'): void
}>()

const router = useRouter()
const subscriptions = ref<Subscription[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const loading = ref(false)
const loadError = ref('')
const modalVisible = ref(false)
const editing = ref<Subscription>()
/** 本账户下其他订阅已使用的套餐模板，新增订阅时从选项中隐藏。 */
const usedPlanIds = ref<string[]>([])
let latestRequest = 0

async function fetchSubscriptions() {
  const request = ++latestRequest
  const accountName = props.account.metadata.name
  loading.value = true
  loadError.value = ''
  try {
    const result = await listSubscriptions({
      accountId: accountName,
      page: page.value,
      size: size.value,
    })
    if (request !== latestRequest) return
    subscriptions.value = result.items
    total.value = result.total
    if (result.totalPages > 0 && page.value > result.totalPages) {
      page.value = result.totalPages
      void fetchSubscriptions()
    }
  } catch {
    if (request === latestRequest) {
      subscriptions.value = []
      total.value = 0
      loadError.value = '当前账户下的订阅加载失败，请重试。'
    }
  } finally {
    if (request === latestRequest) loading.value = false
  }
}

async function loadUsedPlanIds(excludeName?: string) {
  try {
    usedPlanIds.value = await getUsedPlanIds(props.account.metadata.name, excludeName)
  } catch {
    usedPlanIds.value = []
  }
}

function openCreate() {
  editing.value = undefined
  void loadUsedPlanIds()
  modalVisible.value = true
}

function openEdit(subscription: Subscription) {
  editing.value = subscription
  void loadUsedPlanIds(subscription.metadata.name)
  modalVisible.value = true
}

function handlePageChange(value: number) {
  page.value = value
  void fetchSubscriptions()
}

function handleSizeChange(value: number) {
  size.value = value
  page.value = 1
  void fetchSubscriptions()
}

function openDetail(subscription: Subscription) {
  void router.push({
    name: 'SubscriptionPluginDetail',
    params: { name: subscription.metadata.name },
  })
}

function closeModal() {
  modalVisible.value = false
  editing.value = undefined
}

async function handleSaved() {
  emit('reload-references')
  await fetchSubscriptions()
}

function handleDelete(subscription: Subscription) {
  Dialog.warning({
    title: '确认删除订阅？',
    description: `删除「${planLabel(props.names.plans, subscription.spec.planId, subscription.metadata.name)}」后将无法恢复。`,
    confirmType: 'danger',
    onConfirm: async () => {
      try {
        await subscriptionApiClient.deleteSubscription({
          name: subscription.metadata.name,
        })
        Toast.success('订阅已删除')
        emit('reload-references')
        await fetchSubscriptions()
      } catch {
        Toast.error('订阅删除失败，请重试。')
      }
    },
  })
}

watch(
  () => props.account.metadata.name,
  () => {
    subscriptions.value = []
    total.value = 0
    page.value = 1
    closeModal()
    void fetchSubscriptions()
  },
  { immediate: true },
)
</script>

<template>
  <VCard :body-class="['account-subscriptions-body']">
    <template #header>
      <div class="subscriptions-header flex flex-wrap items-center justify-between gap-3 w-full">
        <div>
          <h3>订阅项目</h3>
          <p>该账户下共 {{ total }} 条订阅</p>
        </div>
        <VButton size="sm" color="neutral" variant="solid" @click="openCreate">
          <template #icon>
            <IconAddCircle />
          </template>
          新增订阅
        </VButton>
      </div>
    </template>

    <VLoading v-if="loading" />

    <VEmpty v-else-if="loadError" title="订阅加载失败" :message="loadError">
      <template #actions>
        <VButton @click="fetchSubscriptions">重试</VButton>
      </template>
    </VEmpty>

    <VEmpty v-else-if="total === 0" title="暂无订阅" message="为该平台账户新增第一条订阅项目。">
      <template #actions>
        <VButton color="neutral" variant="solid" @click="openCreate">新增订阅</VButton>
      </template>
    </VEmpty>

    <VEntityContainer v-else>
      <SubscriptionItem
        v-for="subscription in subscriptions"
        :key="subscription.metadata.name"
        :subscription="subscription"
        :names="names"
        :show-provider="false"
        @view-detail="openDetail"
        @edit="openEdit"
        @delete="handleDelete"
      />
    </VEntityContainer>

    <template #footer>
      <div class="list-footer flex items-center justify-between gap-3">
        <span>共 {{ total }} 条订阅</span>
        <VPagination
          :page="page"
          :size="size"
          :total="total"
          :size-options="[10, 20, 50]"
          :show-total="false"
          size-label="条 / 页"
          @update:page="handlePageChange"
          @update:size="handleSizeChange"
        />
      </div>
    </template>
  </VCard>

  <SubscriptionEditingModal
    v-if="modalVisible"
    :key="editing?.metadata.name || `new-${account.metadata.name}`"
    :subscription="editing"
    :current-account="account"
    :current-provider="provider"
    :references="references"
    :references-loading="referencesLoading"
    :references-error="referencesError"
    :used-plan-ids="usedPlanIds"
    @retry-references="emit('retry-references')"
    @saved="handleSaved"
    @close="closeModal"
  />
</template>

<style scoped>
:deep(.account-subscriptions-body) {
  padding: 0;
}

.subscriptions-header {
  /* display: flex flex-wrap align-items justify-content gap width 已迁移至模板 flex flex-wrap items-center justify-between gap-3 w-full */
  padding: 0.75rem 1rem;
}

.subscriptions-header h3 {
  margin: 0;
  color: var(--ui-color-foreground);
  font-size: 0.875rem;
  font-weight: 600;
}

.subscriptions-header p {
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
</style>
