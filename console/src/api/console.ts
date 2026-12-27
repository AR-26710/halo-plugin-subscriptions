import { axiosInstance } from '@halo-dev/api-client'
import type {
  Account,
  BenefitType,
  Category,
  Model,
  PaymentMethod,
  Plan,
  Provider,
  Subscription,
  Tag,
} from '@/api/generated'

const BASE = '/apis/console.api.subscription.plugin.firefly.i/v1alpha1'

export interface PageResult<T> {
  page: number
  size: number
  total: number
  totalPages: number
  hasNext: boolean
  hasPrevious: boolean
  items: T[]
}

export interface ReferencesPayload {
  providers: Provider[]
  accounts: Account[]
  plans: Plan[]
  categories: Category[]
  models: Model[]
  benefitTypes: BenefitType[]
  paymentMethods: PaymentMethod[]
  tags: Tag[]
}

export interface CurrencySpend {
  currency: string
  total: number
  currentMonth: number
  monthlyAverage: number
  transactionCount: number
}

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

export interface SpendRankEntry {
  key: string
  label: string
  amount: number
  transactionCount: number
  share: number
  other: boolean
}

export interface HeatmapCell {
  date: string
  week: number
  weekday: number
  amount: number
  transactionCount: number
  level: number
  future: boolean
}

export interface HeatmapMonthLabel {
  week: number
  label: string
}

export interface HeatmapData {
  cells: HeatmapCell[]
  monthLabels: HeatmapMonthLabel[]
  maxAmount: number
  weeks: number
}

export interface UpcomingItem {
  key: string
  periodName: string
  subscriptionId?: string
  subscriptionName?: string
  planId?: string
  kind: 'renewal' | 'expiry'
  date: string
  timestamp: number
  daysLeft: number
  amount?: number
  currency?: string
  providerId?: string
  providerName?: string
  accountId?: string
  accountName?: string
}

export type SpendDimension = 'provider' | 'category' | 'plan'

export interface StatisticsPayload {
  currencySpends: CurrencySpend[]
  activeCurrency: string
  trend: SpendTrendPoint[]
  rank: SpendRankEntry[]
  heatmap: HeatmapData
  subscriptionTotal: number
  providerTotal: number
  activeEntitlements: number
  periodTotal: number
  upcoming: UpcomingItem[]
  renewalCount: number
  expiryCount: number
  subscriptionNames: Record<string, string>
}

export interface SubscriptionSummary {
  activePeriodCount: number
  periodCount: number
  upcomingCount: number
  renewalCount: number
  expiryCount: number
  transactionCount: number
  spendGroups: CurrencySpend[]
}

export interface SettingsResourceKind {
  kind: 'Category' | 'Model' | 'BenefitType' | 'PaymentMethod' | 'Tag' | 'Plan'
}

export interface SyncChildrenPayload {
  startDate?: string
  endDate?: string
  status?: string
  source?: string
}

export interface CascadeDeleteResult {
  deletedPeriods: number
  deletedTransactions: number
  deletedSubscriptions: number
}

export async function fetchReferences(): Promise<ReferencesPayload> {
  const { data } = await axiosInstance.get<ReferencesPayload>(`${BASE}/references`)
  return data
}

export async function listSubscriptions(params: {
  page?: number
  size?: number
  keyword?: string
  accountId?: string
  providerId?: string
}): Promise<PageResult<Subscription>> {
  const { data } = await axiosInstance.get<PageResult<Subscription>>(`${BASE}/subscriptions`, {
    params: withoutEmpty(params),
  })
  return data
}

export async function sortSubscriptions(names: string[]): Promise<void> {
  await axiosInstance.post(`${BASE}/subscriptions/-/sort`, { names })
}

export async function getSubscriptionCounts(providerId: string): Promise<Record<string, number>> {
  const { data } = await axiosInstance.get<{ counts: Record<string, number> }>(
    `${BASE}/subscriptions/counts`,
    { params: { providerId } },
  )
  return data.counts || {}
}

export async function getUsedPlanIds(accountId: string, excludeName?: string): Promise<string[]> {
  const { data } = await axiosInstance.get<{ planIds: string[] }>(
    `${BASE}/subscriptions/used-plans`,
    { params: withoutEmpty({ accountId, excludeName }) },
  )
  return data.planIds || []
}

export async function findSubscriptionUsingPlan(params: {
  accountId?: string
  providerId?: string
  planId: string
  excludeName?: string
}): Promise<Subscription | null> {
  const { data } = await axiosInstance.get<{ subscription: Subscription | null }>(
    `${BASE}/subscriptions/find-using-plan`,
    { params: withoutEmpty(params) },
  )
  return data.subscription ?? null
}

export async function getSubscriptionSummary(name: string): Promise<SubscriptionSummary> {
  const { data } = await axiosInstance.get<SubscriptionSummary>(
    `${BASE}/subscriptions/${encodeURIComponent(name)}/summary`,
  )
  return data
}

export async function getStatistics(params: {
  months: number
  currency?: string
  dimension?: SpendDimension
}): Promise<StatisticsPayload> {
  const { data } = await axiosInstance.get<StatisticsPayload>(`${BASE}/statistics`, {
    params: withoutEmpty(params),
  })
  return data
}

export async function getDashboardUpcoming(days = 30): Promise<UpcomingItem[]> {
  const { data } = await axiosInstance.get<UpcomingItem[]>(`${BASE}/dashboard/upcoming`, {
    params: { days },
  })
  return data
}

export async function getAppendStart(params: {
  subscriptionId?: string
  planId?: string
  accountId?: string
  providerId?: string
}): Promise<string | null> {
  const { data } = await axiosInstance.get<{ start: string | null }>(`${BASE}/append-start`, {
    params: withoutEmpty(params),
  })
  return data.start ?? null
}

export async function listPlans(params: {
  providerId?: string
  page?: number
  size?: number
}): Promise<PageResult<Plan>> {
  const { data } = await axiosInstance.get<PageResult<Plan>>(`${BASE}/plans`, {
    params: withoutEmpty(params),
  })
  return data
}

export async function listSettingsResources(params: {
  kind: SettingsResourceKind['kind']
  page?: number
  size?: number
  keyword?: string
}): Promise<PageResult<unknown>> {
  const { data } = await axiosInstance.get<PageResult<unknown>>(`${BASE}/settings/resources`, {
    params: withoutEmpty(params),
  })
  return data
}

export async function syncPeriodChildren(
  name: string,
  payload: SyncChildrenPayload,
): Promise<number> {
  const { data } = await axiosInstance.post<{ updated: number }>(
    `${BASE}/entitlement-periods/${encodeURIComponent(name)}/children/sync`,
    payload,
  )
  return data.updated
}

export async function deletePeriodCascade(name: string): Promise<CascadeDeleteResult> {
  const { data } = await axiosInstance.delete<CascadeDeleteResult>(
    `${BASE}/entitlement-periods/${encodeURIComponent(name)}`,
  )
  return data
}

function withoutEmpty<T extends Record<string, unknown>>(params: T): Partial<T> {
  return Object.fromEntries(
    Object.entries(params).filter(
      ([, value]) => value !== undefined && value !== null && value !== '',
    ),
  ) as Partial<T>
}
