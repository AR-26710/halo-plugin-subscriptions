<script setup lang="ts">
import { transactionApiClient } from '@/api'
import { getStatistics } from '@/api/console'
import type { StatisticsPayload } from '@/api/console'
import type { Transaction } from '@/api/generated'
import SpendHeatmap from '@/components/statistics/SpendHeatmap.vue'
import SpendRankList from '@/components/statistics/SpendRankList.vue'
import SpendTransactionTable from '@/components/statistics/SpendTransactionTable.vue'
import SpendTrendChart from '@/components/statistics/SpendTrendChart.vue'
import StatKpiStrip from '@/components/statistics/StatKpiStrip.vue'
import StatSegmented from '@/components/statistics/StatSegmented.vue'
import type { KpiItem, StatMetric, TransactionRow } from '@/components/statistics/types'
import { useSubscriptionReferences } from '@/composables/use-subscription-references'
import { currencyLabel } from '@/domain/currency'
import { excludeDeletingResources, providerLabel } from '@/domain/references'
import type { SpendDimension } from '@/domain/statistics'
import { TRANSACTION_STATUS_OPTIONS, transactionTypeLabel } from '@/domain/transaction'
import { formatAmount } from '@/utils/amount'
import { formatDate, formatDateTime } from '@/utils/date'
import { IconRefreshLine, VAlert, VButton, VCard, VEmpty } from '@halo-dev/components'
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'

/** 金额、趋势、排行与热力图均由后端聚合，页面只保留当前筛选结果。 */
const statistics = ref<StatisticsPayload | null>(null)
const tableTransactions = ref<Transaction[]>([])
const tableTotal = ref(0)
const tablePage = ref(1)
const tableSize = ref(10)
const tableLoading = ref(false)
const tableError = ref(false)
const loading = ref(false)
const loadError = ref('')
let latestRequest = 0
let latestTableRequest = 0

const router = useRouter()
const {
  references,
  names,
  loading: referencesLoading,
  error: referencesError,
  loadReferences,
} = useSubscriptionReferences()

const RANGE_OPTIONS = [
  { label: '近 6 个月', value: '6' },
  { label: '近 12 个月', value: '12' },
]
const METRIC_OPTIONS = [
  { label: '金额', value: 'amount' },
  { label: '笔数', value: 'count' },
]
const DIMENSION_OPTIONS = [
  { label: '供应商', value: 'provider' },
  { label: '业务分类', value: 'category' },
  { label: '套餐', value: 'plan' },
]

const range = ref('12')
const selectedCurrency = ref('')
const metric = ref<StatMetric>('amount')
const dimension = ref<SpendDimension>('provider')
const highlightKey = ref<string | null>(null)
const providerFilter = ref('')
const statusFilter = ref('')

const currencySpends = computed(() => statistics.value?.currencySpends ?? [])
const currencyTabs = computed(() =>
  currencySpends.value.map((group) => ({
    label: currencyLabel(group.currency),
    value: group.currency,
  })),
)
const activeCurrency = computed(() => statistics.value?.activeCurrency ?? '')

const trendPoints = computed(() => statistics.value?.trend ?? [])
const rankEntries = computed(() => statistics.value?.rank ?? [])
const categories = computed(() =>
  rankEntries.value.filter((entry) => !entry.other).map((entry) => entry.key),
)
const labelMap = computed(() => new Map(rankEntries.value.map((entry) => [entry.key, entry.label])))
const heatmap = computed(
  () => statistics.value?.heatmap ?? { cells: [], monthLabels: [], maxAmount: 0, weeks: 53 },
)
const subscriptionNames = computed(() => statistics.value?.subscriptionNames ?? {})

const providerOptions = computed(() => {
  const options: Array<{ label: string; value: string }> = [
    { label: '全部供应商', value: '' },
    ...references.value.providers.map((item) => ({
      label: item.spec.displayName || item.metadata.name,
      value: item.metadata.name,
    })),
  ]
  // 排行榜里可能包含旧数据的 provider 文本或失效引用，补一个选项让下拉可以回显。
  if (providerFilter.value && !options.some((item) => item.value === providerFilter.value)) {
    options.push({
      label: providerLabel(
        names.value.providers,
        providerFilter.value,
        undefined,
        providerFilter.value,
      ),
      value: providerFilter.value,
    })
  }
  return options
})
const statusOptions = computed(() => [
  { label: '全部状态', value: '' },
  ...TRANSACTION_STATUS_OPTIONS.map((item) => ({ label: item.label, value: String(item.value) })),
])

function toTransactionRow(item: Transaction): TransactionRow {
  const spec = item.spec
  return {
    id: item.metadata.name,
    time: formatDateTime(spec.transactionTime),
    name: spec.name || item.metadata.name,
    subscription: subscriptionName(spec.subscriptionId),
    provider: providerLabel(names.value.providers, spec.providerId, undefined, '未设置'),
    type: transactionTypeLabel(spec.transactionType),
    amount: spec.actualAmount ?? spec.originalAmount,
    currency: spec.currency,
    status: spec.status,
  }
}

/** 后端分页返回的当前页明细，引用名称变化时重新映射展示字段。 */
const tableRows = computed(() => tableTransactions.value.map(toTransactionRow))

const upcoming = computed(() => statistics.value?.upcoming ?? [])
const renewalCount = computed(() => statistics.value?.renewalCount ?? 0)
const expiryCount = computed(() => statistics.value?.expiryCount ?? 0)
const activeEntitlements = computed(() => statistics.value?.activeEntitlements ?? 0)
const periodTotal = computed(() => statistics.value?.periodTotal ?? 0)
const subscriptionTotal = computed(() => statistics.value?.subscriptionTotal ?? 0)
const providerTotal = computed(() => statistics.value?.providerTotal ?? 0)
const hasDimensionFilters = computed(() => Boolean(providerFilter.value || statusFilter.value))

const kpiItems = computed<KpiItem[]>(() => {
  const spend = currencySpends.value.find((group) => group.currency === activeCurrency.value)
  return [
    {
      label: '累计实付',
      value: formatAmount(spend?.total ?? 0, activeCurrency.value),
      sub: `${spend?.transactionCount ?? 0} 笔已结算交易`,
    },
    {
      label: '本月实付',
      value: formatAmount(spend?.currentMonth ?? 0, activeCurrency.value),
      sub: `${activeCurrency.value || '—'} · 当前自然月`,
    },
    {
      label: '月均支出',
      value: formatAmount(spend?.monthlyAverage ?? 0, activeCurrency.value),
      sub: `近 ${range.value} 个自然月`,
    },
    {
      label: '订阅总数',
      value: String(subscriptionTotal.value),
      sub: `${providerTotal.value} 个供应商 · ${activeEntitlements.value} 个生效中权益`,
      meter: periodTotal.value ? activeEntitlements.value / periodTotal.value : 0,
    },
    {
      label: '30 天内待处理',
      value: String(upcoming.value.length),
      sub: `${renewalCount.value} 笔预计扣费 · ${expiryCount.value} 个权益到期`,
      tone: upcoming.value.length ? 'warning' : undefined,
    },
  ]
})

function labelOf(key: string): string {
  return labelMap.value.get(key) ?? key
}

function setMetric(value: string) {
  metric.value = value as StatMetric
}

function setCurrency(event: Event) {
  selectedCurrency.value = (event.target as HTMLSelectElement).value
  void fetchStatistics()
}

function setDimension(value: string) {
  dimension.value = value as SpendDimension
  highlightKey.value = null
  void fetchStatistics()
}

function clearDimensionFilters() {
  providerFilter.value = ''
  statusFilter.value = ''
  highlightKey.value = null
}

function selectCategory(key: string) {
  if (!key || key === '__other__') return
  highlightKey.value = null
  if (dimension.value === 'provider') {
    providerFilter.value = key === '__unset__' ? '' : key
  }
}

function subscriptionName(id?: string): string {
  if (!id) return '未关联订阅'
  return subscriptionNames.value[id] ?? id
}

function openSubscription(id?: string) {
  if (id) void router.push({ name: 'SubscriptionPluginDetail', params: { name: id } })
}

/** 后端分页页码越界时收敛到最后一页。 */
function clampPage(page: number, total: number, size: number): number {
  const totalPages = Math.max(1, Math.ceil(total / size))
  return Math.min(Math.max(1, page), totalPages)
}

/** 明细筛选条件下推到后端，列表只持有当前页数据。 */
function tableFieldSelectors(): string[] {
  const selectors: string[] = []
  if (providerFilter.value) selectors.push(`spec.providerId=${providerFilter.value}`)
  if (statusFilter.value) selectors.push(`spec.status=${statusFilter.value}`)
  return selectors
}

async function fetchTablePage() {
  const request = ++latestTableRequest
  tableLoading.value = true
  tableError.value = false
  try {
    const { data } = await transactionApiClient.listTransaction({
      page: tablePage.value,
      size: tableSize.value,
      fieldSelector: tableFieldSelectors(),
      sort: ['spec.transactionTime,desc'],
    })
    if (request !== latestTableRequest) return
    const total = data.total ?? data.items?.length ?? 0
    const nextPage = clampPage(tablePage.value, total, tableSize.value)
    if (nextPage !== tablePage.value) {
      tablePage.value = nextPage
      void fetchTablePage()
      return
    }
    tableTransactions.value = excludeDeletingResources(data.items || [])
    tableTotal.value = total
  } catch {
    if (request === latestTableRequest) {
      tableTransactions.value = []
      tableTotal.value = 0
      tableError.value = true
    }
  } finally {
    if (request === latestTableRequest) tableLoading.value = false
  }
}

function handleTablePageChange(value: number) {
  tablePage.value = value
  void fetchTablePage()
}

function handleTableSizeChange(value: number) {
  tableSize.value = value
  tablePage.value = 1
  void fetchTablePage()
}

watch([providerFilter, statusFilter], () => {
  tablePage.value = 1
  void fetchTablePage()
})

async function fetchStatistics() {
  const request = ++latestRequest
  loading.value = true
  loadError.value = ''
  try {
    const payload = await getStatistics({
      months: Number(range.value),
      currency: selectedCurrency.value || undefined,
      dimension: dimension.value,
    })
    if (request !== latestRequest) return
    statistics.value = payload
  } catch {
    if (request === latestRequest) {
      statistics.value = null
      loadError.value = '订阅统计加载失败，请重试。'
    }
  } finally {
    if (request === latestRequest) loading.value = false
  }
}

function refresh() {
  void Promise.all([fetchStatistics(), fetchTablePage(), loadReferences()])
}

watch(range, () => {
  void fetchStatistics()
})

onMounted(refresh)
</script>

<template>
  <div class="statistics-page">
    <VAlert
      v-if="referencesError"
      type="warning"
      title="订阅配置加载失败"
      :description="referencesError"
      :closable="false"
      role="alert"
    >
      <template #actions>
        <VButton size="sm" @click="loadReferences">重试</VButton>
      </template>
    </VAlert>
    <VAlert v-else-if="referencesLoading" type="info" title="正在加载订阅配置" :closable="false" />

    <VCard :body-class="['stat-card-body']">
      <div class="stat-toolbar">
        <div class="stat-heading">
          <h2 class="stat-title">订阅统计</h2>
          <span class="stat-subtitle">汇总订阅、扣费记录与权益周期</span>
        </div>
        <div class="stat-toolbar-actions">
          <StatSegmented
            :model-value="range"
            :options="RANGE_OPTIONS"
            aria-label="时间范围"
            @update:model-value="range = $event"
          />
          <button
            type="button"
            class="stat-icon-button"
            aria-label="刷新订阅统计"
            title="刷新"
            @click="refresh"
          >
            <IconRefreshLine :class="{ 'is-refreshing': loading }" />
          </button>
        </div>
      </div>

      <div class="stat-filterbar">
        <span class="stat-filter-label">统计币种</span>
        <select
          :value="activeCurrency"
          class="stat-select"
          aria-label="统计币种"
          @change="setCurrency"
        >
          <option v-if="!currencyTabs.length" value="">暂无扣费记录</option>
          <option v-for="option in currencyTabs" :key="option.value" :value="option.value">
            {{ option.label }} ({{ option.value }})
          </option>
        </select>
        <span class="stat-filter-divider"></span>
        <span class="stat-filter-label">拆分维度</span>
        <StatSegmented
          :model-value="dimension"
          :options="DIMENSION_OPTIONS"
          aria-label="拆分维度"
          @update:model-value="setDimension"
        />
        <span class="stat-filter-note">按币种分别统计，不做汇率换算</span>
      </div>

      <div class="stat-kpi-area">
        <div v-if="loadError" class="stat-error">
          <span>{{ loadError }}</span>
          <VButton size="sm" @click="refresh">重试</VButton>
        </div>
        <StatKpiStrip v-else :items="kpiItems" />
      </div>
    </VCard>

    <VCard :body-class="['stat-card-body']" class="stat-min-width">
      <div class="stat-toolbar">
        <div class="stat-heading">
          <h3 class="stat-title">支出趋势</h3>
          <span class="stat-subtitle">近 {{ range }} 个月 · {{ activeCurrency || '—' }}</span>
        </div>
        <StatSegmented
          :model-value="metric"
          :options="METRIC_OPTIONS"
          aria-label="趋势指标"
          @update:model-value="setMetric"
        />
      </div>
      <div class="stat-section-body">
        <div v-if="loadError" class="stat-error">
          <span>趋势数据加载失败</span>
          <VButton size="sm" @click="refresh">重试</VButton>
        </div>
        <div v-else class="stat-trend-grid">
          <SpendTrendChart
            :points="trendPoints"
            :categories="categories"
            :metric="metric"
            :currency="activeCurrency"
            :label-of="labelOf"
            :highlight-key="highlightKey"
          />
          <SpendRankList
            :entries="rankEntries"
            :categories="categories"
            :metric="metric"
            :currency="activeCurrency"
            :highlight-key="highlightKey"
            @select="selectCategory"
            @highlight="highlightKey = $event"
          />
        </div>
      </div>
    </VCard>

    <VCard :body-class="['stat-card-body']">
      <div class="stat-toolbar">
        <div class="stat-heading">
          <h3 class="stat-title">支出热力图</h3>
          <span class="stat-subtitle">最近一年每日实付 · {{ activeCurrency || '—' }}</span>
        </div>
        <span class="stat-toolbar-note">
          单日最高 {{ formatAmount(heatmap.maxAmount, activeCurrency) }}
        </span>
      </div>
      <div class="stat-section-body">
        <div v-if="loadError" class="stat-error">
          <span>热力图数据加载失败</span>
          <VButton size="sm" @click="refresh">重试</VButton>
        </div>
        <SpendHeatmap v-else :data="heatmap" :currency="activeCurrency" />
      </div>
    </VCard>

    <VCard :body-class="['stat-card-body']">
      <div class="stat-toolbar">
        <div class="stat-heading">
          <h3 class="stat-title">扣费明细</h3>
          <span class="stat-subtitle">共 {{ tableTotal }} 条交易</span>
        </div>
        <div class="stat-toolbar-actions">
          <select v-model="providerFilter" class="stat-select" aria-label="按供应商筛选">
            <option v-for="option in providerOptions" :key="option.value" :value="option.value">
              {{ option.label }}
            </option>
          </select>
          <select v-model="statusFilter" class="stat-select" aria-label="按状态筛选">
            <option v-for="option in statusOptions" :key="option.value" :value="option.value">
              {{ option.label }}
            </option>
          </select>
          <button
            v-if="hasDimensionFilters"
            type="button"
            class="stat-text-button"
            @click="clearDimensionFilters"
          >
            清除筛选
          </button>
        </div>
      </div>
      <SpendTransactionTable
        :rows="tableRows"
        :total="tableTotal"
        :page="tablePage"
        :size="tableSize"
        :loading="tableLoading"
        :error="tableError"
        @update:page="handleTablePageChange"
        @update:size="handleTableSizeChange"
        @retry="fetchTablePage"
      />
    </VCard>

    <VCard :body-class="['stat-card-body']">
      <div class="stat-toolbar">
        <div class="stat-heading">
          <h3 class="stat-title">即将续费与到期</h3>
          <span class="stat-subtitle">未来 30 天内的预计扣费与权益到期</span>
        </div>
        <span class="stat-count-chip">{{ upcoming.length }} 项待处理</span>
      </div>
      <div v-if="loadError" class="stat-error">
        <span>待处理事项加载失败</span>
        <VButton size="sm" @click="refresh">重试</VButton>
      </div>
      <div v-else-if="!upcoming.length" class="stat-section-body">
        <VEmpty title="暂无待处理事项" message="未来 30 天没有预计扣费或权益到期。" />
      </div>
      <div v-else class="stat-upcoming-scroll">
        <table class="stat-upcoming-table">
          <thead>
            <tr>
              <th>权益周期</th>
              <th>订阅</th>
              <th>类型</th>
              <th>日期</th>
              <th class="numeric">预计金额</th>
              <th class="numeric">剩余</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in upcoming" :key="item.key">
              <td class="stat-upcoming-strong">{{ item.periodName }}</td>
              <td>
                <button
                  v-if="item.subscriptionId"
                  type="button"
                  class="stat-link"
                  @click="openSubscription(item.subscriptionId)"
                >
                  {{ subscriptionName(item.subscriptionId) }}
                </button>
                <span v-else class="stat-muted">{{ subscriptionName(item.subscriptionId) }}</span>
              </td>
              <td>
                <span
                  class="stat-kind"
                  :class="item.kind === 'renewal' ? 'is-renewal' : 'is-expiry'"
                >
                  {{ item.kind === 'renewal' ? '预计扣费' : '权益到期' }}
                </span>
              </td>
              <td class="stat-muted">{{ formatDate(item.date) }}</td>
              <td class="numeric">
                {{ item.amount !== undefined ? formatAmount(item.amount, item.currency) : '—' }}
              </td>
              <td class="numeric stat-muted">{{ item.daysLeft }} 天</td>
            </tr>
          </tbody>
        </table>
      </div>
    </VCard>
  </div>
</template>

<style scoped>
.statistics-page {
  --stat-accent: var(--ui-color-primary);
  --stat-other-color: #cbd5e1;
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  width: 100%;
  margin-inline: auto;
  padding: 0.5rem;
}
.statistics-page[data-theme='dark'] {
  --stat-other-color: #475569;
}
:deep(.stat-card-body) {
  padding: 0;
}
.stat-min-width {
  min-width: 0;
}
.stat-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem;
  padding: 0.75rem 1rem;
}
.stat-heading {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
  margin-right: auto;
}
.stat-title {
  margin: 0;
  color: var(--ui-color-foreground);
  font-size: 14px;
  font-weight: 600;
}
.stat-subtitle {
  color: var(--ui-color-foreground-subtle);
  font-size: 12px;
}
.stat-toolbar-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem;
}
.stat-toolbar-note {
  color: var(--ui-color-foreground-subtle);
  font-size: 11px;
}
.stat-icon-button {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border: 0;
  border-radius: var(--ui-radius-md);
  background: transparent;
  color: var(--ui-color-foreground-secondary);
  cursor: pointer;
}
.stat-icon-button:hover {
  background: var(--ui-color-surface-hover);
  color: var(--ui-color-foreground);
}
.stat-icon-button svg {
  width: 16px;
  height: 16px;
}
.is-refreshing {
  animation: stat-spin 1s linear infinite;
}
.stat-filterbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem;
  padding: 0.75rem 1rem;
  border-top: 1px solid var(--ui-color-border);
}
.stat-filter-label {
  color: var(--ui-color-foreground-muted);
  font-size: 12px;
  white-space: nowrap;
}
.stat-filter-divider {
  width: 1px;
  height: 18px;
  margin: 0 0.25rem;
  background: var(--ui-color-border);
}
.stat-filter-note {
  margin-left: auto;
  color: var(--ui-color-foreground-subtle);
  font-size: 11px;
}
.stat-kpi-area {
  border-top: 1px solid var(--ui-color-border);
}
.stat-error {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  padding: 1rem;
  color: var(--ui-color-foreground-muted);
  font-size: 13px;
}
.stat-section-body {
  padding: 0.75rem 1rem;
  border-top: 1px solid var(--ui-color-border);
}
.stat-trend-grid {
  display: grid;
  align-items: start;
  gap: 1rem;
  grid-template-columns: minmax(0, 1fr);
}
.stat-select {
  height: 30px;
  min-width: 0;
  padding: 0 10px;
  border: 1px solid var(--ui-color-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-color-surface);
  color: var(--ui-color-foreground-secondary);
  font-size: 12px;
  cursor: pointer;
}
.stat-select:focus {
  border-color: var(--ui-color-border-strong);
  outline: none;
  box-shadow: 0 0 0 var(--ui-focus-ring-width) var(--ui-color-ring);
}
.stat-text-button {
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--ui-color-link);
  font-size: 12px;
  cursor: pointer;
}
.stat-text-button:hover {
  text-decoration: underline;
}
.stat-count-chip,
.stat-kind {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  border-radius: var(--ui-radius-3xl);
  background: var(--ui-color-surface-muted);
  color: var(--ui-color-foreground-secondary);
  font-size: 11px;
  font-weight: 500;
  white-space: nowrap;
}
.stat-kind.is-renewal {
  background: var(--ui-color-primary-soft);
  color: var(--ui-color-primary-strong);
}
.stat-kind.is-expiry {
  background: var(--ui-color-warning-soft);
  color: var(--ui-color-warning-strong);
}
.stat-upcoming-scroll {
  overflow-x: auto;
}
.stat-upcoming-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}
.stat-upcoming-table th {
  padding: 7px 9px 6px;
  border-bottom: 1px solid var(--ui-color-border);
  background: var(--ui-color-surface-hover-subtle);
  color: var(--ui-color-foreground-muted);
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.04em;
  text-align: left;
  white-space: nowrap;
}
.stat-upcoming-table td {
  padding: 6px 9px;
  border-top: 1px solid var(--ui-color-border);
  color: var(--ui-color-foreground-secondary);
  white-space: nowrap;
}
.stat-upcoming-table tr:hover td {
  background: var(--ui-color-surface-hover-subtle);
}
.stat-upcoming-table .numeric {
  text-align: right;
}
.stat-upcoming-strong {
  color: var(--ui-color-foreground);
  font-weight: 500;
}
.stat-muted {
  color: var(--ui-color-foreground-muted);
}
.stat-link {
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--ui-color-link);
  font-size: 12px;
  cursor: pointer;
}
.stat-link:hover {
  text-decoration: underline;
}
@keyframes stat-spin {
  to {
    transform: rotate(360deg);
  }
}
@media (min-width: 1280px) {
  .stat-trend-grid {
    grid-template-columns: minmax(0, 1fr) 240px;
  }
}
</style>
