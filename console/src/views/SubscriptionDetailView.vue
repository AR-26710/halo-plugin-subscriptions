<script setup lang="ts">
import type { EntitlementPeriod, Subscription, Transaction } from '@/api/generated'
import { entitlementPeriodApiClient, subscriptionApiClient, transactionApiClient } from '@/api'
import { deletePeriodCascade, getSubscriptionSummary } from '@/api/console'
import type { SubscriptionSummary } from '@/api/console'
import EntitlementPeriodEditModal from '@/components/entitlement/EntitlementPeriodEditModal.vue'
import EntitlementPeriodEditingModal from '@/components/entitlement/EntitlementPeriodEditingModal.vue'
import EntitlementPeriodList from '@/components/entitlement/EntitlementPeriodList.vue'
import PlatformIcon from '@/components/shared/PlatformIcon.vue'
import SubscriptionEditingModal from '@/components/subscription/SubscriptionEditingModal.vue'
import TransactionEditingModal from '@/components/transaction/TransactionEditingModal.vue'
import TransactionList from '@/components/transaction/TransactionList.vue'
import { useSubscriptionReferences } from '@/composables/use-subscription-references'
import {
  accountLabel,
  excludeDeletingResources,
  planLabel,
  providerLabel,
} from '@/domain/references'
import { formatAmount } from '@/utils/amount'
import { formatDateTime } from '@/utils/date'
import {
  Dialog,
  Toast,
  VAlert,
  VButton,
  VCard,
  VLoading,
  VPageHeader,
  VTabbar,
} from '@halo-dev/components'
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()
const {
  references,
  names,
  loading: referencesLoading,
  error: referencesError,
  loadReferences,
} = useSubscriptionReferences()

const subscription = ref<Subscription | null>(null)
/** 当前页交易记录，排序与分页由后端完成。 */
const transactions = ref<Transaction[]>([])
/** 当前页权益周期，排序与分页由后端完成。 */
const periods = ref<EntitlementPeriod[]>([])
/** 侧栏概览由后端汇总，避免拉取全量周期与交易。 */
const summary = ref<SubscriptionSummary | null>(null)
const transactionTotal = ref(0)
const periodTotal = ref(0)
const transactionPage = ref(1)
const transactionSize = ref(10)
const periodPage = ref(1)
const periodSize = ref(10)
const transactionLoading = ref(false)
const periodLoading = ref(false)
const loading = ref(false)
const error = ref('')
const subscriptionModalVisible = ref(false)
const periodModalVisible = ref(false)
const editingPeriod = ref<EntitlementPeriod | null>(null)
const editingTransaction = ref<Transaction | null>(null)
let latestRequest = 0
let latestPeriodRequest = 0
let latestTransactionRequest = 0

type DetailTab = 'periods' | 'transactions'

const detailTabs: Array<Record<string, string>> = [
  { id: 'periods', label: '权益周期' },
  { id: 'transactions', label: '交易历史' },
]
const activeTab = ref<DetailTab>('periods')

function handleTabChange(value: string | number) {
  activeTab.value = String(value) as DetailTab
}

const subscriptionSpec = computed(() => subscription.value?.spec)

const provider = computed(() =>
  references.value.providers.find(
    (item) => item.metadata.name === subscriptionSpec.value?.providerId,
  ),
)

const account = computed(() =>
  references.value.accounts.find(
    (item) => item.metadata.name === subscriptionSpec.value?.accountId,
  ),
)

const providerName = computed(() =>
  providerLabel(
    names.value.providers,
    subscriptionSpec.value?.providerId,
    subscriptionSpec.value?.provider,
    '未设置',
  ),
)

const accountName = computed(() =>
  accountLabel(names.value.accounts, subscriptionSpec.value?.accountId, '未设置'),
)

const planName = computed(() =>
  planLabel(names.value.plans, subscriptionSpec.value?.planId, '未设置'),
)

const createdAt = computed(() => formatDateTime(subscription.value?.metadata.creationTimestamp))

const transactionSearchName = computed(() => subscription.value?.metadata.name ?? '')

/** 左栏摘要指标来自后端汇总，不随列表分页变化。 */
const activePeriodCount = computed(() => summary.value?.activePeriodCount ?? 0)

const summaryPeriodTotal = computed(() => summary.value?.periodCount ?? 0)

const upcomingCount = computed(() => summary.value?.upcomingCount ?? 0)

const spendSummary = computed(() => {
  const groups = summary.value?.spendGroups ?? []
  if (groups.length === 0) {
    return { value: '—', sub: '暂无已结算交易' }
  }
  const count = groups.reduce((sum, group) => sum + group.transactionCount, 0)
  return {
    value: groups.map((group) => formatAmount(group.total, group.currency)).join(' · '),
    sub: `${count} 笔已结算 · ${groups.length} 种币种`,
  }
})

const statItems = computed(() => [
  {
    label: '生效权益',
    value: String(activePeriodCount.value),
    suffix: ` / ${summaryPeriodTotal.value}`,
    sub: '个权益周期',
    small: false,
    tone: '',
  },
  {
    label: '累计实付',
    value: spendSummary.value.value,
    suffix: '',
    sub: spendSummary.value.sub,
    small: true,
    tone: '',
  },
  {
    label: '扣费记录',
    value: String(summary.value?.transactionCount ?? 0),
    suffix: ' 笔',
    sub: '已登记交易',
    small: false,
    tone: '',
  },
  {
    label: '30 天内待处理',
    value: String(upcomingCount.value),
    suffix: ' 项',
    sub: '预计扣费与权益到期',
    small: false,
    tone: upcomingCount.value ? 'warning' : '',
  },
])

/** 后端分页页码越界时收敛到最后一页，避免删除末页数据后停留在空页。 */
function clampPage(page: number, total: number, size: number): number {
  const totalPages = Math.max(1, Math.ceil(total / size))
  return Math.min(Math.max(1, page), totalPages)
}

async function fetchPeriodPage() {
  const name = subscription.value?.metadata.name ?? (route.params.name as string)
  const request = ++latestPeriodRequest
  periodLoading.value = true
  try {
    const { data } = await entitlementPeriodApiClient.listEntitlementPeriod({
      page: periodPage.value,
      size: periodSize.value,
      fieldSelector: [`spec.subscriptionId=${name}`],
      sort: ['spec.startDate,desc'],
    })
    if (request !== latestPeriodRequest) return
    const total = data.total ?? data.items?.length ?? 0
    const nextPage = clampPage(periodPage.value, total, periodSize.value)
    if (nextPage !== periodPage.value) {
      periodPage.value = nextPage
      void fetchPeriodPage()
      return
    }
    periods.value = excludeDeletingResources(data.items || [])
    periodTotal.value = total
  } catch {
    if (request === latestPeriodRequest) {
      periods.value = []
      periodTotal.value = 0
      error.value = '权益周期加载失败'
    }
  } finally {
    if (request === latestPeriodRequest) periodLoading.value = false
  }
}

async function fetchTransactionPage() {
  const name = subscription.value?.metadata.name ?? (route.params.name as string)
  const request = ++latestTransactionRequest
  transactionLoading.value = true
  try {
    const { data } = await transactionApiClient.listTransaction({
      page: transactionPage.value,
      size: transactionSize.value,
      fieldSelector: [`spec.subscriptionId=${name}`],
      sort: ['spec.transactionTime,desc'],
    })
    if (request !== latestTransactionRequest) return
    const total = data.total ?? data.items?.length ?? 0
    const nextPage = clampPage(transactionPage.value, total, transactionSize.value)
    if (nextPage !== transactionPage.value) {
      transactionPage.value = nextPage
      void fetchTransactionPage()
      return
    }
    transactions.value = excludeDeletingResources(data.items || [])
    transactionTotal.value = total
  } catch {
    if (request === latestTransactionRequest) {
      transactions.value = []
      transactionTotal.value = 0
      error.value = '交易记录加载失败'
    }
  } finally {
    if (request === latestTransactionRequest) transactionLoading.value = false
  }
}

/** 侧栏概览直接使用后端汇总结果。 */
async function fetchSummary(name: string, request: number) {
  try {
    const result = await getSubscriptionSummary(name)
    if (request !== latestRequest) return
    summary.value = result
  } catch {
    if (request === latestRequest) {
      summary.value = null
    }
  }
}

function handlePeriodPageChange(value: number) {
  periodPage.value = value
  void fetchPeriodPage()
}

function handlePeriodSizeChange(value: number) {
  periodSize.value = value
  periodPage.value = 1
  void fetchPeriodPage()
}

function handleTransactionPageChange(value: number) {
  transactionPage.value = value
  void fetchTransactionPage()
}

function handleTransactionSizeChange(value: number) {
  transactionSize.value = value
  transactionPage.value = 1
  void fetchTransactionPage()
}

async function fetchData() {
  const request = ++latestRequest
  loading.value = true
  error.value = ''

  const name = route.params.name as string

  try {
    const { data: subData } = await subscriptionApiClient.getSubscription({ name })
    if (request !== latestRequest) return
    subscription.value = subData

    await Promise.all([fetchPeriodPage(), fetchTransactionPage(), fetchSummary(name, request)])
  } catch (err) {
    if (request === latestRequest) {
      // 订阅可能在编辑弹窗内被删除，此时无需再展示加载错误，直接返回来源页。
      const status = (err as { response?: { status?: number } })?.response?.status
      if (status === 404) {
        goBack()
        return
      }
      error.value = '订阅详情加载失败'
    }
  } finally {
    if (request === latestRequest) loading.value = false
  }
}

function goBack() {
  const accountId = subscription.value?.spec.accountId
  if (accountId) {
    void router.push({ name: 'SubscriptionPluginAccountDetail', params: { name: accountId } })
    return
  }
  void router.push({ name: 'SubscriptionPluginList' })
}

function goSubscriptions() {
  void router.push({ name: 'SubscriptionPluginList' })
}

function goAccount() {
  const accountId = subscription.value?.spec.accountId
  if (!accountId) return
  void router.push({ name: 'SubscriptionPluginAccountDetail', params: { name: accountId } })
}

function handleDeleteSubscription() {
  const target = subscription.value
  if (!target) return
  Dialog.warning({
    title: '确认删除订阅？',
    description: `删除「${planName.value}」后将无法恢复，已关联的权益周期与扣费记录会保留。`,
    confirmType: 'danger',
    onConfirm: async () => {
      try {
        await subscriptionApiClient.deleteSubscription({ name: target.metadata.name })
        Toast.success('订阅已删除')
        subscriptionModalVisible.value = false
        goBack()
      } catch {
        Toast.error('订阅删除失败，请重试。')
      }
    },
  })
}

function handleDeleteTransaction(transaction: Transaction) {
  Dialog.warning({
    title: '确认删除扣费记录？',
    description: `删除「${transaction.spec.name}」后将无法恢复。`,
    confirmType: 'danger',
    onConfirm: async () => {
      try {
        await transactionApiClient.deleteTransaction({ name: transaction.metadata.name })
        Toast.success('扣费记录已删除')
        await fetchData()
      } catch {
        Toast.error('扣费记录删除失败，请重试。')
      }
    },
  })
}

function handleDeletePeriod(period: EntitlementPeriod) {
  Dialog.warning({
    title: '确认删除权益周期？',
    description: period.spec.parentPeriodId
      ? `删除「${period.spec.name}」及其关联的交易历史后将无法恢复。`
      : `删除「${period.spec.name}」时将一并删除其随附会员的权益周期及关联交易历史，且无法恢复。`,
    confirmType: 'danger',
    onConfirm: async () => {
      try {
        await deletePeriodCascade(period.metadata.name)
        Toast.success('权益周期已删除')
        await fetchData()
      } catch {
        Toast.error('权益周期删除失败，请重试。')
      }
    },
  })
}

function handleEditTransaction(transaction: Transaction) {
  editingTransaction.value = transaction
}

function handleEditPeriod(period: EntitlementPeriod) {
  editingPeriod.value = period
}

onMounted(() => {
  void Promise.all([fetchData(), loadReferences()])
})
</script>

<template>
  <div class="detail-page flex flex-col gap-3 w-full p-2">
    <VPageHeader>
      <template #actions>
        <VButton
          v-if="activeTab === 'periods'"
          size="sm"
          color="neutral" variant="solid"
          @click="periodModalVisible = true"
        >
          添加权益周期
        </VButton>
        <VButton size="sm" color="neutral" variant="solid" @click="goSubscriptions">返回订阅列表</VButton>
      </template>
    </VPageHeader>

    <div v-if="loading" class="loading-wrap flex justify-center p-12">
      <VLoading />
    </div>

    <VAlert v-else-if="error" color="danger" :title="error">
      <template #actions>
        <VButton size="sm" @click="fetchData">重试</VButton>
      </template>
    </VAlert>

    <template v-else-if="subscription">
      <div v-if="referencesError || referencesLoading" class="reference-alert flex flex-col">
        <VAlert
          v-if="referencesError"
          color="warning"
          title="订阅配置加载失败"
          :description="referencesError"
          :closable="false"
        >
          <template #actions>
            <VButton size="sm" @click="loadReferences">重试</VButton>
          </template>
        </VAlert>
        <VAlert v-else color="info" title="正在加载订阅配置" :closable="false" />
      </div>

      <div class="detail-layout grid items-start gap-3">
        <aside class="detail-aside flex flex-col gap-3 min-w-0">
          <VCard :body-class="['overview-card-body']">
            <div class="overview-identity flex items-start p-4">
              <PlatformIcon
                v-if="subscription.spec.iconImage"
                :image="subscription.spec.iconImage"
                :size="56"
              />
              <PlatformIcon v-else-if="provider" :image="provider.spec.iconImage" :size="56" />
              <span v-else class="overview-avatar inline-flex shrink-0 items-center justify-center">
                {{ planName.slice(0, 1).toUpperCase() }}
              </span>
              <div class="overview-identity__content flex-1 min-w-0">
                <h2>{{ planName }}</h2>
                <span class="status-badge inline-flex items-center mt-2" :class="activePeriodCount ? 'is-active' : 'is-idle'">
                  <span class="status-badge__dot"></span>
                  {{ activePeriodCount ? '有生效权益' : '暂无生效权益' }}
                </span>
              </div>
            </div>

            <div class="overview-actions flex flex-wrap gap-2 px-4 pb-4">
              <VButton size="sm" color="neutral" variant="solid" @click="subscriptionModalVisible = true">
                编辑订阅
              </VButton>
              <VButton v-if="subscription.spec.accountId" size="sm" @click="goAccount">
                查看账户
              </VButton>
              <VButton size="sm" color="danger" variant="ghost" @click="handleDeleteSubscription">
                删除
              </VButton>
            </div>

            <section class="overview-section">
              <h3>订阅信息</h3>
              <dl class="info-list grid m-0">
                <div class="flex flex-col min-w-0">
                  <dt>所属供应商</dt>
                  <dd>{{ providerName }}</dd>
                </div>
                <div class="flex flex-col min-w-0">
                  <dt>所属平台账户</dt>
                  <dd>{{ accountName }}</dd>
                </div>
                <div class="flex flex-col min-w-0">
                  <dt>关联套餐</dt>
                  <dd>{{ planName }}</dd>
                </div>
                <div class="flex flex-col min-w-0">
                  <dt>创建时间</dt>
                  <dd>{{ createdAt }}</dd>
                </div>
              </dl>
            </section>

            <section class="overview-section">
              <h3>订阅概览</h3>
              <div class="stat-grid grid gap-2">
                <div
                  v-for="item in statItems"
                  :key="item.label"
                  class="stat-item flex flex-col min-w-0"
                  :class="{ 'is-warning': item.tone === 'warning' }"
                >
                  <span class="stat-item__label">{{ item.label }}</span>
                  <span class="stat-item__value" :class="{ 'is-amount': item.small }">
                    {{ item.value }}<small v-if="item.suffix">{{ item.suffix }}</small>
                  </span>
                  <span class="stat-item__sub">{{ item.sub }}</span>
                </div>
              </div>
            </section>
          </VCard>
        </aside>

        <div class="detail-main flex flex-col gap-3 min-w-0">
          <div class="detail-tabs flex items-center min-w-0">
            <VTabbar
              :active-id="activeTab"
              :items="detailTabs"
              type="pills"
              @change="handleTabChange"
            />
          </div>

          <EntitlementPeriodList
            v-if="activeTab === 'periods'"
            :periods="periods"
            :total="periodTotal"
            :page="periodPage"
            :size="periodSize"
            :loading="periodLoading"
            :names="names"
            @update:page="handlePeriodPageChange"
            @update:size="handlePeriodSizeChange"
            @edit="handleEditPeriod"
            @delete="handleDeletePeriod"
          />

          <TransactionList
            v-else
            :transactions="transactions"
            :total="transactionTotal"
            :page="transactionPage"
            :size="transactionSize"
            :loading="transactionLoading"
            :names="names"
            @update:page="handleTransactionPageChange"
            @update:size="handleTransactionSizeChange"
            @edit="handleEditTransaction"
            @delete="handleDeleteTransaction"
          />
        </div>
      </div>

      <SubscriptionEditingModal
        v-if="subscriptionModalVisible"
        :key="`subscription-edit-${subscription.metadata.name}`"
        :subscription="subscription"
        :current-provider="provider"
        :current-account="account"
        :references="references"
        :references-loading="referencesLoading"
        :references-error="referencesError"
        @retry-references="loadReferences"
        @saved="fetchData"
        @close="subscriptionModalVisible = false"
      />

      <EntitlementPeriodEditingModal
        v-if="periodModalVisible"
        :key="`period-create-${transactionSearchName}`"
        :subscription="subscription"
        :references="references"
        @saved="fetchData"
        @close="periodModalVisible = false"
      />

      <EntitlementPeriodEditModal
        v-if="editingPeriod"
        :period="editingPeriod"
        :names="names"
        @saved="fetchData"
        @close="editingPeriod = null"
      />

      <TransactionEditingModal
        v-if="editingTransaction && subscription"
        :transaction="editingTransaction"
        :subscription="subscription"
        :references="references"
        :names="names"
        @saved="fetchData"
        @close="editingTransaction = null"
      />
    </template>
  </div>
</template>

<style scoped>
.detail-page {
  /* display: flex flex-direction: column gap width padding 已迁移至模板 flex flex-col gap-3 w-full p-2 */
  margin-inline: auto;
}

.loading-wrap {
  /* display: flex justify-content padding 已迁移至模板 flex justify-center p-12 */
}

.reference-alert {
  /* display: flex flex-direction: column 已迁移至模板 flex flex-col */
}

/* 宽屏左侧信息栏 + 右侧列表主区；窄屏回退单列。 */
.detail-layout {
  /* display: grid align-items gap 已迁移至模板 grid items-start gap-3 */
  grid-template-columns: minmax(0, 1fr);
}

.detail-aside,
.detail-main {
  /* display: flex flex-direction: column gap min-width: 0 已迁移至模板 flex flex-col gap-3 min-w-0 */
}

.detail-tabs {
  /* display: flex align-items min-width: 0 已迁移至模板 flex items-center min-w-0 */
  padding: 0.375rem 0.5rem;
  border: 1px solid var(--ui-color-border);
  border-radius: var(--ui-radius-lg);
  background-color: var(--ui-color-surface);
}

.detail-tabs :deep(.tabbar-wrapper) {
  min-width: 0;
}

:deep(.overview-card-body) {
  padding: 0;
}

.overview-identity {
  /* display: flex align-items padding 已迁移至模板 flex items-start p-4 */
  gap: 0.875rem;
}

.overview-avatar {
  /* display: inline-flex flex: none align-items justify-content 已迁移至模板 inline-flex shrink-0 items-center justify-center */
  width: 56px;
  height: 56px;
  border-radius: var(--ui-radius-lg);
  background: var(--ui-color-primary);
  color: var(--ui-color-primary-foreground);
  font-size: 1.375rem;
  font-weight: 600;
  line-height: 1;
}

.overview-identity__content {
  /* flex: 1 min-width: 0 已迁移至模板 flex-1 min-w-0 */
}

.overview-identity__content h2 {
  margin: 0;
  color: var(--ui-color-foreground);
  font-size: 1.0625rem;
  font-weight: 600;
  overflow-wrap: anywhere;
}

.status-badge {
  /* display: inline-flex align-items margin-top 已迁移至模板 inline-flex items-center mt-2 */
  gap: 0.375rem;
  padding: 0.125rem 0.5rem;
  border-radius: var(--ui-radius-3xl);
  background: var(--ui-color-surface-muted);
  color: var(--ui-color-foreground-muted);
  font-size: 0.6875rem;
  font-weight: 500;
  white-space: nowrap;
}

.status-badge.is-active {
  background: var(--ui-color-success-soft);
  color: var(--ui-color-success-strong);
}

.status-badge__dot {
  width: 0.375rem;
  height: 0.375rem;
  border-radius: var(--ui-radius-3xl);
  background: var(--ui-color-border-strong);
}

.status-badge.is-active .status-badge__dot {
  background: var(--ui-color-success);
}

.overview-actions {
  /* display: flex flex-wrap gap padding 已迁移至模板 flex flex-wrap gap-2 px-4 pb-4 */
}

.overview-section {
  padding: 0.875rem 1rem;
  border-top: 1px solid var(--ui-color-border);
}

.overview-section h3 {
  margin: 0 0 0.75rem;
  color: var(--ui-color-foreground);
  font-size: 0.8125rem;
  font-weight: 600;
}

.info-list {
  /* display: grid margin 已迁移至模板 grid m-0 */
  grid-template-columns: minmax(0, 1fr);
  gap: 0.625rem;
}

.info-list > div {
  /* display: flex flex-direction: column min-width: 0 已迁移至模板 flex flex-col min-w-0 */
  gap: 0.125rem;
}

.info-list dt {
  color: var(--ui-color-foreground-muted);
  font-size: 0.6875rem;
}

.info-list dd {
  margin: 0;
  color: var(--ui-color-foreground-secondary);
  font-size: 0.8125rem;
  overflow-wrap: anywhere;
}

.stat-grid {
  /* display: grid gap 已迁移至模板 grid gap-2 */
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.stat-item {
  /* display: flex flex-direction: column min-width: 0 已迁移至模板 flex flex-col min-w-0 */
  gap: 0.125rem;
  padding: 0.625rem 0.75rem;
  border: 1px solid var(--ui-color-border);
  border-radius: var(--ui-radius-lg);
  background-color: var(--ui-color-surface-hover-subtle);
}

.stat-item__label {
  color: var(--ui-color-foreground-subtle);
  font-size: 0.6875rem;
  white-space: nowrap;
}

.stat-item__value {
  color: var(--ui-color-foreground);
  font-size: 1.125rem;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  line-height: 1.25;
  overflow-wrap: anywhere;
}

.stat-item__value.is-amount {
  font-size: 0.875rem;
}

.stat-item__value small {
  color: var(--ui-color-foreground-subtle);
  font-size: 0.6875rem;
  font-weight: 400;
}

.stat-item__sub {
  color: var(--ui-color-foreground-subtle);
  font-size: 0.625rem;
  overflow-wrap: anywhere;
}

.stat-item.is-warning {
  border-color: var(--ui-color-warning-soft);
  background-color: var(--ui-color-warning-soft);
}

.stat-item.is-warning .stat-item__value {
  color: var(--ui-color-warning-strong);
}

@media (min-width: 48rem) {
  .info-list {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (min-width: 64rem) {
  .detail-layout {
    grid-template-columns: 20rem minmax(0, 1fr);
  }

  .detail-aside {
    position: sticky;
    top: 0.5rem;
  }

  .info-list {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
