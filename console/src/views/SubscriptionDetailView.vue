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
import { t } from '@/locales'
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

const detailTabs = computed<Array<Record<string, string>>>(() => [
  { id: 'periods', label: t('entitlement.noun') },
  { id: 'transactions', label: t('subscription.detail.transaction_history') },
])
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
    t('common.not_set'),
  ),
)

const accountName = computed(() =>
  accountLabel(names.value.accounts, subscriptionSpec.value?.accountId, t('common.not_set')),
)

const planName = computed(() =>
  planLabel(names.value.plans, subscriptionSpec.value?.planId, t('common.not_set')),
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
    return { value: '—', sub: t('subscription.detail.no_settled_transactions') }
  }
  const count = groups.reduce((sum, group) => sum + group.transactionCount, 0)
  return {
    value: groups.map((group) => formatAmount(group.total, group.currency)).join(' · '),
    sub: t('subscription.detail.settled_summary', { count, currencies: groups.length }),
  }
})

const statItems = computed(() => [
  {
    label: t('subscription.detail.active_entitlements'),
    value: String(activePeriodCount.value),
    suffix: ` / ${summaryPeriodTotal.value}`,
    sub: t('entitlement.units.periods'),
    small: false,
    tone: '',
  },
  {
    label: t('subscription.detail.total_paid'),
    value: spendSummary.value.value,
    suffix: '',
    sub: spendSummary.value.sub,
    small: true,
    tone: '',
  },
  {
    label: t('subscription.detail.charge_records'),
    value: String(summary.value?.transactionCount ?? 0),
    suffix: ` ${t('common.units.records')}`,
    sub: t('subscription.detail.recorded_transactions'),
    small: false,
    tone: '',
  },
  {
    label: t('subscription.detail.pending_30_days'),
    value: String(upcomingCount.value),
    suffix: ` ${t('common.units.entries')}`,
    sub: t('subscription.detail.upcoming'),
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
      error.value = t('entitlement.error.load_failed')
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
      error.value = t('transaction.error.load_failed')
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
      error.value = t('subscription.detail.error.load_failed')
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
    title: t('subscription.confirm.delete'),
    description: t('subscription.confirm.delete_message_keep_related', {
      plan: planName.value,
    }),
    confirmType: 'danger',
    onConfirm: async () => {
      try {
        await subscriptionApiClient.deleteSubscription({ name: target.metadata.name })
        Toast.success(t('subscription.toast.deleted'))
        subscriptionModalVisible.value = false
        goBack()
      } catch {
        Toast.error(t('subscription.error.delete_failed'))
      }
    },
  })
}

function handleDeleteTransaction(transaction: Transaction) {
  Dialog.warning({
    title: t('subscription.detail.confirm.delete_charge'),
    description: t('common.confirm.delete_irreversible', { name: transaction.spec.name }),
    confirmType: 'danger',
    onConfirm: async () => {
      try {
        await transactionApiClient.deleteTransaction({ name: transaction.metadata.name })
        Toast.success(t('subscription.detail.toast.charge_deleted'))
        await fetchData()
      } catch {
        Toast.error(t('subscription.detail.error.charge_delete_failed'))
      }
    },
  })
}

function handleDeletePeriod(period: EntitlementPeriod) {
  Dialog.warning({
    title: t('entitlement.confirm.delete'),
    description: period.spec.parentPeriodId
      ? t('entitlement.confirm.delete_message', { name: period.spec.name })
      : t('entitlement.confirm.delete_message_with_included', {
          name: period.spec.name,
        }),
    confirmType: 'danger',
    onConfirm: async () => {
      try {
        await deletePeriodCascade(period.metadata.name)
        Toast.success(t('entitlement.toast.deleted'))
        await fetchData()
      } catch {
        Toast.error(t('entitlement.error.delete_failed'))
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
          {{ t('entitlement.action.create') }}
        </VButton>
        <VButton size="sm" color="neutral" variant="solid" @click="goSubscriptions">{{ t('subscription.detail.back_to_list') }}</VButton>
      </template>
    </VPageHeader>

    <div v-if="loading" class="loading-wrap flex justify-center p-12">
      <VLoading />
    </div>

    <VAlert v-else-if="error" color="danger" :title="error">
      <template #actions>
        <VButton size="sm" @click="fetchData">{{ t('common.actions.retry') }}</VButton>
      </template>
    </VAlert>

    <template v-else-if="subscription">
      <div v-if="referencesError || referencesLoading" class="reference-alert flex flex-col">
        <VAlert
          v-if="referencesError"
          color="warning"
          :title="t('subscription.error.settings_load_failed')"
          :description="referencesError"
          :closable="false"
        >
          <template #actions>
            <VButton size="sm" @click="loadReferences">{{ t('common.actions.retry') }}</VButton>
          </template>
        </VAlert>
        <VAlert v-else color="info" :title="t('subscription.form.settings_loading')" :closable="false" />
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
                  {{ activePeriodCount ? t('subscription.detail.has_active_entitlements') : t('subscription.detail.no_active_entitlements') }}
                </span>
              </div>
            </div>

            <div class="overview-actions flex flex-wrap gap-2 px-4 pb-4">
              <VButton size="sm" color="neutral" variant="solid" @click="subscriptionModalVisible = true">
                {{ t('subscription.action.edit') }}
              </VButton>
              <VButton v-if="subscription.spec.accountId" size="sm" @click="goAccount">
                {{ t('account.action.view') }}
              </VButton>
              <VButton size="sm" color="danger" variant="ghost" @click="handleDeleteSubscription">
                {{ t('common.actions.delete') }}
              </VButton>
            </div>

            <section class="overview-section">
              <h3>{{ t('subscription.detail.section.info') }}</h3>
              <dl class="info-list grid m-0">
                <div class="flex flex-col min-w-0">
                  <dt>{{ t('account.fields.provider') }}</dt>
                  <dd>{{ providerName }}</dd>
                </div>
                <div class="flex flex-col min-w-0">
                  <dt>{{ t('subscription.fields.account') }}</dt>
                  <dd>{{ accountName }}</dd>
                </div>
                <div class="flex flex-col min-w-0">
                  <dt>{{ t('subscription.fields.plan') }}</dt>
                  <dd>{{ planName }}</dd>
                </div>
                <div class="flex flex-col min-w-0">
                  <dt>{{ t('common.fields.created_at') }}</dt>
                  <dd>{{ createdAt }}</dd>
                </div>
              </dl>
            </section>

            <section class="overview-section">
              <h3>{{ t('subscription.detail.section.overview') }}</h3>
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
