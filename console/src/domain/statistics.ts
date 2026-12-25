import {
  EntitlementPeriodSpecStatusEnum as PeriodStatuses,
  TransactionSpecStatusEnum as TransactionStatuses,
} from '@/api/generated'
import type {
  EntitlementPeriod,
  Plan,
  Subscription,
  Transaction,
  TransactionSpec,
} from '@/api/generated'
import { normalizeCurrency } from '@/domain/currency'
import { providerLabel } from '@/domain/references'
import type { ReferenceNameMaps } from '@/domain/references'
import { effectiveEntitlementStatus, entitlementStatusLabel } from '@/domain/transaction'
import { getLocale, t } from '@/locales'

/**
 * 订阅统计口径。
 *
 * 当前模型中 Subscription 只保留名称与资源引用，金额来自 Transaction、有效期与状态来自
 * EntitlementPeriod、业务分类来自 Plan 关联的 Category。因此统计不再读取 Subscription 上的
 * 价格、周期或状态字段。金额一律按币种分别汇总，不做汇率换算。
 */

/** 只有实际结算的交易参与金额统计：待处理、处理中、失败与已取消都不代表已发生的支出。 */
const SETTLED_STATUSES: ReadonlySet<string> = new Set([
  TransactionStatuses.Completed,
  TransactionStatuses.Refunded,
  TransactionStatuses.PartiallyRefunded,
])

const DAY_IN_MS = 24 * 60 * 60 * 1000

export function isSettledTransaction(spec: Partial<TransactionSpec>): boolean {
  return SETTLED_STATUSES.has(spec.status ?? '')
}

/**
 * 取交易的统计金额。实付金额优先（包含 0 的免费权益），历史数据缺失时回退到原价。
 * 退款记录按约定保存为负数，直接累加即可完成抵扣。
 */
export function transactionAmount(spec: Partial<TransactionSpec>): number | undefined {
  const amount = spec.actualAmount ?? spec.originalAmount
  return typeof amount === 'number' && Number.isFinite(amount) ? amount : undefined
}

function parseDate(value?: string): Date | undefined {
  if (!value) return undefined
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? undefined : date
}

function monthKey(date: Date): string {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`
}

/** 最近 months 个自然月（含当前月），按时间升序，形如 2026-11。 */
function recentMonthKeys(months: number, now: Date): string[] {
  const keys: string[] = []
  for (let offset = months - 1; offset >= 0; offset--) {
    keys.push(monthKey(new Date(now.getFullYear(), now.getMonth() - offset, 1)))
  }
  return keys
}

function windowSize(months: number): number {
  return Math.max(1, Math.trunc(months))
}

/** 月份短标签：中文为「11月」，英文为「Nov」。 */
function monthLabel(month: number): string {
  if (getLocale() === 'zh-CN') {
    return `${month}月`
  }
  const date = new Date(2024, month - 1, 1)
  return new Intl.DateTimeFormat('en', { month: 'short' }).format(date)
}

export interface CurrencySpend {
  currency: string
  /** 累计实付，包含退款负数抵扣。 */
  total: number
  /** 当前自然月实付。 */
  currentMonth: number
  /** 最近 months 个自然月的月均实付。 */
  monthlyAverage: number
  transactionCount: number
}

/**
 * 按币种汇总交易实付金额。
 *
 * 交易时间缺失或非法时仍计入累计金额，但不参与「本月」「月均」与月度趋势，避免把无法归月
 * 的金额错误摊到某个月份。
 */
export function summarizeSpendByCurrency(
  transactions: Transaction[],
  now: Date = new Date(),
  months = 12,
): CurrencySpend[] {
  const size = windowSize(months)
  const windowMonths = new Set(recentMonthKeys(size, now))
  const currentMonth = monthKey(now)
  const groups = new Map<string, CurrencySpend>()

  for (const transaction of transactions) {
    const spec = transaction.spec
    if (!isSettledTransaction(spec)) continue
    const amount = transactionAmount(spec)
    if (amount === undefined) continue

    const currency = normalizeCurrency(spec.currency)
    const group = groups.get(currency) ?? {
      currency,
      total: 0,
      currentMonth: 0,
      monthlyAverage: 0,
      transactionCount: 0,
    }
    group.total += amount
    group.transactionCount += 1

    const date = parseDate(spec.transactionTime)
    if (date) {
      const key = monthKey(date)
      if (key === currentMonth) group.currentMonth += amount
      if (windowMonths.has(key)) group.monthlyAverage += amount
    }
    groups.set(currency, group)
  }

  return [...groups.values()]
    .map((group) => ({ ...group, monthlyAverage: group.monthlyAverage / size }))
    .sort((a, b) => Math.abs(b.total) - Math.abs(a.total) || a.currency.localeCompare(b.currency))
}

export interface MonthlySpendPoint {
  key: string
  label: string
  totals: Array<{ currency: string; amount: number }>
}

/** 最近 months 个自然月的实付趋势，每月按币种拆分。 */
export function monthlySpendTrend(
  transactions: Transaction[],
  months = 12,
  now: Date = new Date(),
): MonthlySpendPoint[] {
  const size = windowSize(months)
  const keys = recentMonthKeys(size, now)
  const allowed = new Set(keys)
  const buckets = new Map<string, Map<string, number>>()

  for (const transaction of transactions) {
    const spec = transaction.spec
    if (!isSettledTransaction(spec)) continue
    const amount = transactionAmount(spec)
    const date = parseDate(spec.transactionTime)
    if (amount === undefined || !date) continue

    const key = monthKey(date)
    if (!allowed.has(key)) continue
    const currency = normalizeCurrency(spec.currency)
    const bucket = buckets.get(key) ?? new Map<string, number>()
    bucket.set(currency, (bucket.get(currency) ?? 0) + amount)
    buckets.set(key, bucket)
  }

  return keys.map((key) => ({
    key,
    label: monthLabel(Number(key.slice(5))),
    totals: [...(buckets.get(key) ?? new Map<string, number>()).entries()]
      .map(([currency, amount]) => ({ currency, amount }))
      .sort((a, b) => a.currency.localeCompare(b.currency)),
  }))
}

export interface ProviderSpend {
  key: string
  label: string
  amount: number
  transactionCount: number
}

export interface ProviderSpendGroup {
  currency: string
  items: ProviderSpend[]
}

/**
 * 按供应商汇总支出。交易自身带 providerId 时优先使用；否则通过 subscriptionId 回退到
 * 订阅上的供应商引用，最后才回退到历史 provider 文本，避免旧数据被归入「未设置」。
 */
export function spendByProvider(
  transactions: Transaction[],
  subscriptions: Subscription[],
  names: ReferenceNameMaps,
): ProviderSpendGroup[] {
  const subscriptionProviders = new Map(
    subscriptions.map((subscription) => [
      subscription.metadata.name,
      { id: subscription.spec.providerId, legacy: subscription.spec.provider },
    ]),
  )
  const groups = new Map<string, Map<string, ProviderSpend>>()

  for (const transaction of transactions) {
    const spec = transaction.spec
    if (!isSettledTransaction(spec)) continue
    const amount = transactionAmount(spec)
    if (amount === undefined) continue

    const fallback = spec.subscriptionId
      ? subscriptionProviders.get(spec.subscriptionId)
      : undefined
    const providerId = spec.providerId ?? fallback?.id
    const legacy = fallback?.legacy
    const key = providerId || legacy || '__unset__'
    const label = providerLabel(names.providers, providerId, legacy, t('common.not_set'))
    const currency = normalizeCurrency(spec.currency)

    const currencyGroup = groups.get(currency) ?? new Map<string, ProviderSpend>()
    const item = currencyGroup.get(key) ?? { key, label, amount: 0, transactionCount: 0 }
    item.amount += amount
    item.transactionCount += 1
    currencyGroup.set(key, item)
    groups.set(currency, currencyGroup)
  }

  return [...groups.entries()]
    .map(([currency, items]) => ({
      currency,
      items: [...items.values()].sort((a, b) => b.amount - a.amount),
    }))
    .sort((a, b) => a.currency.localeCompare(b.currency))
}

export interface CategoryCount {
  key: string
  label: string
  count: number
}

/**
 * 按业务分类统计订阅数。套餐模板关联在权益周期上，因此取每个订阅最近一个权益周期的
 * planId（历史数据可回退到 Subscription.planId），再由 Plan.categoryId 解析分类显示名。
 */
export function subscriptionsByCategory(
  subscriptions: Subscription[],
  periods: EntitlementPeriod[],
  plans: Plan[],
  names: ReferenceNameMaps,
): CategoryCount[] {
  const categoryByPlan = new Map(
    plans.map((plan) => [plan.metadata.name, plan.spec.categoryId] as const),
  )
  const sortedPeriods = [...periods].sort((a, b) => {
    const left = parseDate(a.spec.startDate)?.getTime() ?? 0
    const right = parseDate(b.spec.startDate)?.getTime() ?? 0
    return right - left
  })
  const latestPlanBySubscription = new Map<string, string | undefined>()
  for (const period of sortedPeriods) {
    const subscriptionId = period.spec.subscriptionId
    if (subscriptionId && !latestPlanBySubscription.has(subscriptionId)) {
      latestPlanBySubscription.set(subscriptionId, period.spec.planId)
    }
  }

  const groups = new Map<string, CategoryCount>()
  for (const subscription of subscriptions) {
    const planId =
      latestPlanBySubscription.get(subscription.metadata.name) ?? subscription.spec.planId
    const categoryId = planId ? categoryByPlan.get(planId) : undefined
    const key = categoryId || '__uncategorized__'
    const label = categoryId ? (names.categories.get(categoryId) ?? categoryId) : t('statistics.unlabeled.uncategorized')
    const group = groups.get(key) ?? { key, label, count: 0 }
    group.count += 1
    groups.set(key, group)
  }

  // 同数量时保留 Map 的插入顺序，避免依赖中文 localeCompare 的排序结果。
  return [...groups.values()].sort((a, b) => b.count - a.count)
}

export interface StatusCount {
  status: string
  label: string
  count: number
}

/** 权益周期状态分布，使用展示用推导状态（未开始→待生效、已结束→已过期）。 */
export function entitlementStatusBreakdown(
  periods: EntitlementPeriod[],
  now: Date = new Date(),
): StatusCount[] {
  const counts = new Map<string, number>()
  for (const period of periods) {
    const status = effectiveEntitlementStatus(period.spec, now) ?? PeriodStatuses.Active
    counts.set(status, (counts.get(status) ?? 0) + 1)
  }

  const preferred = [
    PeriodStatuses.Active,
    PeriodStatuses.Pending,
    PeriodStatuses.Paused,
    PeriodStatuses.Expired,
    PeriodStatuses.Revoked,
  ]
  const ordered = [
    ...preferred,
    ...[...counts.keys()].filter((status) => !preferred.includes(status as never)),
  ]
  return ordered
    .filter((status) => (counts.get(status) ?? 0) > 0)
    .map((status) => ({
      status,
      label: entitlementStatusLabel(status),
      count: counts.get(status) ?? 0,
    }))
}

export function countActiveEntitlements(
  periods: EntitlementPeriod[],
  now: Date = new Date(),
): number {
  return periods.filter(
    (period) =>
      (effectiveEntitlementStatus(period.spec, now) ?? PeriodStatuses.Active) ===
      PeriodStatuses.Active,
  ).length
}

export interface UpcomingItem {
  key: string
  periodName: string
  subscriptionId?: string
  planId?: string
  kind: 'renewal' | 'expiry'
  /** 原始时间值，便于页面按本地时区格式化。 */
  date: string
  timestamp: number
  daysLeft: number
  amount?: number
  currency?: string
}

/**
 * 未来 days 天内预计扣费或权益到期的周期。已过期、已撤销的周期不再提醒；同一个周期同时
 * 配置了下次扣费日与结束日时会返回两条，由 kind 区分。
 */
export function upcomingItems(
  periods: EntitlementPeriod[],
  days = 30,
  now: Date = new Date(),
): UpcomingItem[] {
  const start = now.getTime()
  const end = start + Math.max(0, days) * DAY_IN_MS
  const items: UpcomingItem[] = []

  for (const period of periods) {
    const spec = period.spec
    // 随附会员与主周期共用到期时间，只保留主周期提醒，避免重复。
    if (spec.parentPeriodId) continue
    const status = effectiveEntitlementStatus(spec, now) ?? PeriodStatuses.Active
    if (status === PeriodStatuses.Expired || status === PeriodStatuses.Revoked) continue

    const candidates: Array<{ kind: 'renewal' | 'expiry'; value?: string }> = [
      { kind: 'renewal', value: spec.nextBillingDate },
      { kind: 'expiry', value: spec.endDate },
    ]
    for (const candidate of candidates) {
      const raw = candidate.value
      if (!raw) continue
      const date = parseDate(raw)
      if (!date) continue
      const timestamp = date.getTime()
      if (timestamp < start || timestamp > end) continue
      items.push({
        key: `${period.metadata.name}-${candidate.kind}`,
        periodName: spec.name,
        subscriptionId: spec.subscriptionId,
        planId: spec.planId,
        kind: candidate.kind,
        date: raw,
        timestamp,
        daysLeft: Math.max(0, Math.ceil((timestamp - start) / DAY_IN_MS)),
        amount: candidate.kind === 'renewal' ? spec.estimatedNextBillingAmount : undefined,
        currency: candidate.kind === 'renewal' ? spec.estimatedNextBillingCurrency : undefined,
      })
    }
  }

  return items.sort((a, b) => a.timestamp - b.timestamp || a.key.localeCompare(b.key))
}

// ============ 仪表盘视图数据 ============

export type SpendDimension = 'provider' | 'category' | 'plan'

export interface SpendSegment {
  key: string
  label: string
  amount: number
  transactionCount: number
}

export interface SpendTrendPoint {
  key: string
  label: string
  total: number
  transactionCount: number
  segments: SpendSegment[]
}

export interface SpendTrendOptions {
  currency: string
  dimension: SpendDimension
  months?: number
  now?: Date
  subscriptions?: Subscription[]
  periods?: EntitlementPeriod[]
  plans?: Plan[]
  names?: ReferenceNameMaps
}

const EMPTY_NAME_MAPS: ReferenceNameMaps = {
  providers: new Map(),
  accounts: new Map(),
  plans: new Map(),
  categories: new Map(),
  models: new Map(),
  benefitTypes: new Map(),
  paymentMethods: new Map(),
  tags: new Map(),
}

interface SubscriptionDimensionInfo {
  name: string
  planId?: string
  providerId?: string
  legacyProvider?: string
  categoryId?: string
}

/** 汇总每个订阅用于拆分维度的信息，分类沿用「最新权益周期的套餐」口径。 */
function buildSubscriptionDimensionInfo(
  subscriptions: Subscription[],
  periods: EntitlementPeriod[],
  plans: Plan[],
): Map<string, SubscriptionDimensionInfo> {
  const categoryByPlan = new Map(
    plans.map((plan) => [plan.metadata.name, plan.spec.categoryId] as const),
  )
  const planNames = new Map(plans.map((plan) => [plan.metadata.name, plan.spec.name] as const))
  const sortedPeriods = [...periods].sort((a, b) => {
    const left = parseDate(a.spec.startDate)?.getTime() ?? 0
    const right = parseDate(b.spec.startDate)?.getTime() ?? 0
    return right - left
  })
  const latestPlan = new Map<string, string | undefined>()
  for (const item of sortedPeriods) {
    const subscriptionId = item.spec.subscriptionId
    if (subscriptionId && !latestPlan.has(subscriptionId)) {
      latestPlan.set(subscriptionId, item.spec.planId)
    }
  }

  return new Map(
    subscriptions.map((item) => {
      const planId = latestPlan.get(item.metadata.name) ?? item.spec.planId
      const resolvedPlanId = planId || undefined
      return [
        item.metadata.name,
        {
          name: resolvedPlanId ? (planNames.get(resolvedPlanId) ?? resolvedPlanId) : item.metadata.name,
          planId: resolvedPlanId,
          providerId: item.spec.providerId,
          legacyProvider: item.spec.provider,
          categoryId: resolvedPlanId ? categoryByPlan.get(resolvedPlanId) : undefined,
        },
      ]
    }),
  )
}

function dimensionOf(
  spec: Partial<TransactionSpec>,
  dimension: SpendDimension,
  info: Map<string, SubscriptionDimensionInfo>,
  names: ReferenceNameMaps,
): { key: string; label: string } {
  const linked = spec.subscriptionId ? info.get(spec.subscriptionId) : undefined

  if (dimension === 'provider') {
    const providerId = spec.providerId ?? linked?.providerId
    const legacy = linked?.legacyProvider
    return {
      key: providerId || legacy || '__unset__',
      label: providerLabel(names.providers, providerId, legacy, t('common.not_set')),
    }
  }
  if (dimension === 'category') {
    const categoryId = linked?.categoryId
    return {
      key: categoryId || '__uncategorized__',
      label: categoryId ? (names.categories.get(categoryId) ?? categoryId) : t('statistics.unlabeled.uncategorized'),
    }
  }
  const planId = linked?.planId
  return {
    key: planId || '__unset__',
    label: planId ? linked?.name || planId : t('statistics.unlabeled.no_plan'),
  }
}

/**
 * 按指定维度拆分的月度支出趋势。只统计已结算、币种匹配且交易时间落在窗口内的记录，
 * 退款负数在所属维度内直接抵扣。
 */
export function spendTrendByDimension(
  transactions: Transaction[],
  options: SpendTrendOptions,
): SpendTrendPoint[] {
  const now = options.now ?? new Date()
  const size = windowSize(options.months ?? 12)
  const keys = recentMonthKeys(size, now)
  const allowed = new Set(keys)
  const currency = normalizeCurrency(options.currency)
  const info = buildSubscriptionDimensionInfo(
    options.subscriptions ?? [],
    options.periods ?? [],
    options.plans ?? [],
  )
  const names = options.names ?? EMPTY_NAME_MAPS
  const buckets = new Map<string, Map<string, SpendSegment>>()

  for (const item of transactions) {
    const spec = item.spec
    if (!isSettledTransaction(spec)) continue
    const amount = transactionAmount(spec)
    const date = parseDate(spec.transactionTime)
    if (amount === undefined || !date) continue
    if (normalizeCurrency(spec.currency) !== currency) continue
    const month = monthKey(date)
    if (!allowed.has(month)) continue

    const { key, label } = dimensionOf(spec, options.dimension, info, names)
    const bucket = buckets.get(month) ?? new Map<string, SpendSegment>()
    const segment = bucket.get(key) ?? { key, label, amount: 0, transactionCount: 0 }
    segment.amount += amount
    segment.transactionCount += 1
    bucket.set(key, segment)
    buckets.set(month, bucket)
  }

  return keys.map((key) => {
    const bucket = buckets.get(key)
    const segments = bucket ? [...bucket.values()].sort((a, b) => b.amount - a.amount) : []
    return {
      key,
      label: monthLabel(Number(key.slice(5))),
      total: segments.reduce((sum, segment) => sum + segment.amount, 0),
      transactionCount: segments.reduce((sum, segment) => sum + segment.transactionCount, 0),
      segments,
    }
  })
}

export interface SpendRankEntry {
  key: string
  label: string
  amount: number
  transactionCount: number
  /** 0-1，按正向金额占比计算。 */
  share: number
  other: boolean
}

/** 把趋势点聚合成 Top N 排行榜，其余合并为「其他」。 */
export function rankSpendByDimension(points: SpendTrendPoint[], topN = 6): SpendRankEntry[] {
  const size = Math.max(1, Math.trunc(topN))
  const merged = new Map<string, Omit<SpendRankEntry, 'share' | 'other'>>()
  for (const point of points) {
    for (const segment of point.segments) {
      const entry = merged.get(segment.key) ?? {
        key: segment.key,
        label: segment.label,
        amount: 0,
        transactionCount: 0,
      }
      entry.amount += segment.amount
      entry.transactionCount += segment.transactionCount
      merged.set(segment.key, entry)
    }
  }

  const sorted = [...merged.values()].sort((a, b) => b.amount - a.amount)
  const total = sorted.reduce((sum, item) => sum + Math.max(0, item.amount), 0)
  const shareOf = (amount: number) => (total > 0 ? Math.max(0, amount) / total : 0)
  const top = sorted
    .slice(0, size)
    .map((item) => ({ ...item, share: shareOf(item.amount), other: false }))
  const rest = sorted.slice(size)
  if (rest.length === 0) return top

  const amount = rest.reduce((sum, item) => sum + item.amount, 0)
  top.push({
    key: '__other__',
    label: t('statistics.other_with_count', { count: rest.length }),
    amount,
    transactionCount: rest.reduce((sum, item) => sum + item.transactionCount, 0),
    share: shareOf(amount),
    other: true,
  })
  return top
}

export interface SpendHeatmapCell {
  /** 本地时区的 YYYY-MM-DD。 */
  date: string
  week: number
  /** 周一为 0，周日为 6。 */
  weekday: number
  amount: number
  transactionCount: number
  /** 0-4 色阶；未来日期恒为 0。 */
  level: number
  future: boolean
}

export interface SpendHeatmapMonthLabel {
  week: number
  label: string
}

export interface SpendHeatmapData {
  cells: SpendHeatmapCell[]
  monthLabels: SpendHeatmapMonthLabel[]
  maxAmount: number
  weeks: number
}

function dateKey(date: Date): string {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

function mondayBasedWeekday(date: Date): number {
  return (date.getDay() + 6) % 7
}

/** 最近 weeks 周（按周一为首列）的每日实付热力图，用于观察扣费集中度。 */
export function dailySpendHeatmap(
  transactions: Transaction[],
  currency: string,
  now: Date = new Date(),
  weeks = 53,
): SpendHeatmapData {
  const size = Math.max(1, Math.trunc(weeks))
  const target = normalizeCurrency(currency)
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  const start = new Date(
    today.getFullYear(),
    today.getMonth(),
    today.getDate() - mondayBasedWeekday(today) - (size - 1) * 7,
  )
  const byDate = new Map<string, { amount: number; transactionCount: number }>()

  for (const item of transactions) {
    const spec = item.spec
    if (!isSettledTransaction(spec)) continue
    const amount = transactionAmount(spec)
    const date = parseDate(spec.transactionTime)
    if (amount === undefined || !date) continue
    if (normalizeCurrency(spec.currency) !== target) continue
    const key = dateKey(date)
    const entry = byDate.get(key) ?? { amount: 0, transactionCount: 0 }
    entry.amount += amount
    entry.transactionCount += 1
    byDate.set(key, entry)
  }

  const raw: Array<Omit<SpendHeatmapCell, 'level'>> = []
  const monthLabels: SpendHeatmapMonthLabel[] = []
  let lastMonth = -1
  for (let week = 0; week < size; week++) {
    const firstDay = new Date(start.getFullYear(), start.getMonth(), start.getDate() + week * 7)
    if (firstDay.getMonth() !== lastMonth) {
      lastMonth = firstDay.getMonth()
      monthLabels.push({ week, label: String(firstDay.getMonth() + 1) })
    }
    for (let weekday = 0; weekday < 7; weekday++) {
      const date = new Date(
        start.getFullYear(),
        start.getMonth(),
        start.getDate() + week * 7 + weekday,
      )
      const key = dateKey(date)
      const measured = byDate.get(key)
      raw.push({
        date: key,
        week,
        weekday,
        amount: measured?.amount ?? 0,
        transactionCount: measured?.transactionCount ?? 0,
        future: date.getTime() > today.getTime(),
      })
    }
  }

  const maxAmount = Math.max(0, ...raw.map((cell) => cell.amount))
  const cells = raw.map((cell) => ({
    ...cell,
    level:
      cell.future || cell.amount <= 0 || maxAmount === 0
        ? 0
        : Math.min(4, Math.max(1, Math.ceil((cell.amount / maxAmount) * 4))),
  }))
  return { cells, monthLabels, maxAmount, weeks: size }
}
