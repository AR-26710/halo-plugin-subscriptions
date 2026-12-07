import { describe, expect, it } from 'vitest'
import type { EntitlementPeriod, Plan, Subscription, Transaction } from '@/api/generated'
import { createReferenceNameMaps, emptySubscriptionReferences } from '@/domain/references'
import {
  countActiveEntitlements,
  dailySpendHeatmap,
  entitlementStatusBreakdown,
  isSettledTransaction,
  monthlySpendTrend,
  rankSpendByDimension,
  spendByProvider,
  spendTrendByDimension,
  subscriptionsByCategory,
  summarizeSpendByCurrency,
  transactionAmount,
  upcomingItems,
} from '@/domain/statistics'
import type { SpendTrendPoint } from '@/domain/statistics'

const DAY = 24 * 60 * 60 * 1000
const NOW = new Date(2026, 10, 24, 12, 0, 0)

function transaction(spec: Record<string, unknown>): Transaction {
  return {
    apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
    kind: 'Transaction',
    metadata: { name: 'transaction-x' },
    spec,
  } as unknown as Transaction
}

function period(spec: Record<string, unknown>): EntitlementPeriod {
  return {
    apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
    kind: 'EntitlementPeriod',
    metadata: { name: 'period-x' },
    spec,
  } as unknown as EntitlementPeriod
}

function subscription(metadataName: string, spec: Record<string, unknown>): Subscription {
  return {
    apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
    kind: 'Subscription',
    metadata: { name: metadataName },
    spec,
  } as unknown as Subscription
}

describe('transaction settlement and amounts', () => {
  it('only counts settled transactions', () => {
    expect(isSettledTransaction({ status: 'completed' })).toBe(true)
    expect(isSettledTransaction({ status: 'refunded' })).toBe(true)
    expect(isSettledTransaction({ status: 'partially_refunded' })).toBe(true)
    expect(isSettledTransaction({ status: 'pending' })).toBe(false)
    expect(isSettledTransaction({ status: 'processing' })).toBe(false)
    expect(isSettledTransaction({ status: 'failed' })).toBe(false)
    expect(isSettledTransaction({ status: 'cancelled' })).toBe(false)
    expect(isSettledTransaction({})).toBe(false)
  })

  it('prefers actualAmount including zero and falls back to originalAmount', () => {
    expect(transactionAmount({ actualAmount: 0 })).toBe(0)
    expect(transactionAmount({ actualAmount: 15, originalAmount: 20 })).toBe(15)
    expect(transactionAmount({ originalAmount: 20 })).toBe(20)
    expect(transactionAmount({})).toBeUndefined()
  })
})

describe('currency spend summary', () => {
  const transactions = [
    transaction({
      status: 'completed',
      actualAmount: 100,
      currency: 'CNY',
      transactionTime: '2026-11-05T10:00:00Z',
    }),
    transaction({
      status: 'completed',
      actualAmount: 60,
      currency: 'CNY',
      transactionTime: '2026-10-05T10:00:00Z',
    }),
    transaction({
      status: 'refunded',
      actualAmount: -10,
      currency: 'CNY',
      transactionTime: '2026-10-20T10:00:00Z',
    }),
    transaction({
      status: 'completed',
      actualAmount: 8,
      currency: 'USD',
      transactionTime: '2026-11-10T10:00:00Z',
    }),
    transaction({
      status: 'pending',
      actualAmount: 999,
      currency: 'CNY',
      transactionTime: '2026-11-11T10:00:00Z',
    }),
    transaction({ status: 'completed', actualAmount: 50, currency: 'CNY' }),
  ]

  it('sums per currency with refund offset and excludes unsettled records', () => {
    const groups = summarizeSpendByCurrency(transactions, NOW)
    const cny = groups.find((group) => group.currency === 'CNY')
    const usd = groups.find((group) => group.currency === 'USD')

    expect(cny).toMatchObject({
      total: 100 + 60 - 10 + 50,
      currentMonth: 100,
      transactionCount: 4,
    })
    expect(cny?.monthlyAverage).toBeCloseTo((100 + 60 - 10) / 12, 10)
    expect(usd).toMatchObject({ total: 8, currentMonth: 8, transactionCount: 1 })
    expect(usd?.monthlyAverage).toBeCloseTo(8 / 12, 10)
  })

  it('normalizes missing currencies to CNY', () => {
    const groups = summarizeSpendByCurrency(
      [
        transaction({
          status: 'completed',
          actualAmount: 30,
          transactionTime: '2026-11-12T10:00:00Z',
        }),
      ],
      NOW,
    )
    expect(groups).toHaveLength(1)
    expect(groups[0]?.currency).toBe('CNY')
    expect(groups[0]?.total).toBe(30)
  })

  it('sorts groups by total spending', () => {
    const groups = summarizeSpendByCurrency(transactions, NOW)
    expect(groups[0]?.currency).toBe('CNY')
  })
})

describe('monthly spend trend', () => {
  it('returns a fixed window of months and only includes settled records inside it', () => {
    const transactions = [
      transaction({
        status: 'completed',
        actualAmount: 100,
        currency: 'CNY',
        transactionTime: '2026-11-05T10:00:00Z',
      }),
      transaction({
        status: 'completed',
        actualAmount: 60,
        currency: 'CNY',
        transactionTime: '2026-10-05T10:00:00Z',
      }),
      transaction({
        status: 'completed',
        actualAmount: 500,
        currency: 'CNY',
        transactionTime: '2026-08-05T10:00:00Z',
      }),
      transaction({
        status: 'cancelled',
        actualAmount: 70,
        currency: 'CNY',
        transactionTime: '2026-09-05T10:00:00Z',
      }),
    ]
    const points = monthlySpendTrend(transactions, 3, NOW)

    expect(points.map((point) => point.key)).toEqual(['2026-09', '2026-10', '2026-11'])
    expect(points.map((point) => point.label)).toEqual(['9月', '10月', '11月'])
    expect(points[0]?.totals).toEqual([])
    expect(points[1]?.totals).toEqual([{ currency: 'CNY', amount: 60 }])
    expect(points[2]?.totals).toEqual([{ currency: 'CNY', amount: 100 }])
  })

  it('keeps currencies separated inside each month', () => {
    const transactions = [
      transaction({
        status: 'completed',
        actualAmount: 10,
        currency: 'CNY',
        transactionTime: '2026-11-01T10:00:00Z',
      }),
      transaction({
        status: 'completed',
        actualAmount: 4,
        currency: 'USD',
        transactionTime: '2026-11-02T10:00:00Z',
      }),
    ]
    const [current] = monthlySpendTrend(transactions, 1, NOW)
    expect(current?.totals).toEqual([
      { currency: 'CNY', amount: 10 },
      { currency: 'USD', amount: 4 },
    ])
  })
})

describe('provider spend breakdown', () => {
  const names = createReferenceNameMaps({
    ...emptySubscriptionReferences(),
    providers: [
      {
        apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
        kind: 'Provider',
        metadata: { name: 'provider-netflix' },
        spec: { displayName: 'Netflix' },
      } as never,
    ],
  })
  const subscriptions = [
    subscription('sub-netflix', { providerId: 'provider-netflix' }),
    subscription('sub-legacy', { provider: '旧平台' }),
  ]

  it('resolves provider via the transaction, then the subscription reference', () => {
    const transactions = [
      transaction({
        status: 'completed',
        actualAmount: 100,
        currency: 'CNY',
        subscriptionId: 'sub-netflix',
      }),
      transaction({
        status: 'completed',
        actualAmount: 20,
        currency: 'CNY',
        providerId: 'provider-missing',
      }),
      transaction({
        status: 'completed',
        actualAmount: 30,
        currency: 'CNY',
        subscriptionId: 'sub-legacy',
      }),
      transaction({
        status: 'completed',
        actualAmount: 5,
        currency: 'USD',
        subscriptionId: 'sub-netflix',
      }),
      transaction({ status: 'completed', actualAmount: 8, currency: 'CNY' }),
    ]
    const groups = spendByProvider(transactions, subscriptions, names)
    const cny = groups.find((group) => group.currency === 'CNY')

    expect(cny?.items).toEqual([
      { key: 'provider-netflix', label: 'Netflix', amount: 100, transactionCount: 1 },
      { key: '旧平台', label: '旧平台', amount: 30, transactionCount: 1 },
      { key: 'provider-missing', label: 'provider-missing', amount: 20, transactionCount: 1 },
      { key: '__unset__', label: '未设置', amount: 8, transactionCount: 1 },
    ])
    expect(groups.find((group) => group.currency === 'USD')?.items).toEqual([
      { key: 'provider-netflix', label: 'Netflix', amount: 5, transactionCount: 1 },
    ])
  })
})

describe('subscription category breakdown', () => {
  const names = createReferenceNameMaps({
    ...emptySubscriptionReferences(),
    categories: [
      {
        apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
        kind: 'Category',
        metadata: { name: 'category-video' },
        spec: { id: 'video', displayName: '视频' },
      } as never,
    ],
  })
  const plans = [
    {
      apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
      kind: 'Plan',
      metadata: { name: 'plan-video' },
      spec: { name: '视频年费', categoryId: 'video' },
    },
    {
      apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
      kind: 'Plan',
      metadata: { name: 'plan-music' },
      spec: { name: '音乐月费', categoryId: 'music' },
    },
  ] as unknown as Plan[]
  const periods = [
    period({
      name: '最新周期',
      subscriptionId: 'sub-a',
      planId: 'plan-video',
      startDate: '2026-11-01T00:00:00Z',
      status: 'active',
    }),
    period({
      name: '旧周期',
      subscriptionId: 'sub-a',
      planId: 'plan-music',
      startDate: '2026-10-01T00:00:00Z',
      status: 'active',
    }),
  ]
  const subscriptions = [
    subscription('sub-a', {}),
    subscription('sub-b', { planId: 'plan-music' }),
    subscription('sub-c', {}),
  ]

  it('uses the latest entitlement period plan and counts uncategorized subscriptions', () => {
    const result = subscriptionsByCategory(subscriptions, periods, plans, names)
    expect(result).toEqual([
      { key: 'video', label: '视频', count: 1 },
      { key: 'music', label: 'music', count: 1 },
      { key: '__uncategorized__', label: '未分类', count: 1 },
    ])
  })
})

describe('entitlement status breakdown', () => {
  const periods = [
    period({
      status: 'active',
      startDate: '2026-11-01T00:00:00Z',
      endDate: '2026-12-01T00:00:00Z',
    }),
    period({
      status: 'active',
      startDate: '2026-12-15T00:00:00Z',
      endDate: '2027-01-15T00:00:00Z',
    }),
    period({
      status: 'active',
      startDate: '2026-09-01T00:00:00Z',
      endDate: '2026-10-01T00:00:00Z',
    }),
    period({
      status: 'revoked',
      startDate: '2026-11-01T00:00:00Z',
      endDate: '2026-12-01T00:00:00Z',
    }),
    period({ status: 'active' }),
  ]

  it('derives display statuses from the validity window', () => {
    expect(entitlementStatusBreakdown(periods, NOW)).toEqual([
      { status: 'active', label: '生效中', count: 2 },
      { status: 'pending', label: '待生效', count: 1 },
      { status: 'expired', label: '已过期', count: 1 },
      { status: 'revoked', label: '已撤销', count: 1 },
    ])
    expect(countActiveEntitlements(periods, NOW)).toBe(2)
  })
})

describe('upcoming charges and expiries', () => {
  const renewalDate = new Date(NOW.getTime() + 7 * DAY - 60_000).toISOString()
  const expiryDate = new Date(NOW.getTime() + 12 * DAY - 60_000).toISOString()

  it('collects renewals and expiries inside the window and sorts by time', () => {
    const periods = [
      period({
        name: '即将到期',
        status: 'active',
        nextBillingDate: renewalDate,
        endDate: expiryDate,
        estimatedNextBillingAmount: 25,
        estimatedNextBillingCurrency: 'CNY',
      }),
      period({
        name: '早已过期',
        status: 'active',
        nextBillingDate: new Date(NOW.getTime() - 5 * DAY).toISOString(),
      }),
      period({
        name: '远期周期',
        status: 'active',
        nextBillingDate: new Date(NOW.getTime() + 60 * DAY).toISOString(),
      }),
      period({ name: '已撤销周期', status: 'revoked', nextBillingDate: renewalDate }),
    ]

    const items = upcomingItems(periods, 30, NOW)
    expect(items).toHaveLength(2)
    expect(items[0]).toMatchObject({ kind: 'renewal', periodName: '即将到期', daysLeft: 7 })
    expect(items[1]).toMatchObject({ kind: 'expiry', daysLeft: 12 })
    expect(items[0]?.amount).toBe(25)
    expect(items[0]?.currency).toBe('CNY')
    expect(items[1]?.amount).toBeUndefined()
  })

  it('skips included membership periods to avoid duplicate reminders', () => {
    const periods = [
      period({
        name: '主周期',
        status: 'active',
        nextBillingDate: renewalDate,
        endDate: expiryDate,
      }),
      period({
        name: '随附会员',
        status: 'active',
        parentPeriodId: 'period-parent',
        nextBillingDate: renewalDate,
        endDate: expiryDate,
      }),
    ]

    const items = upcomingItems(periods, 30, NOW)
    expect(items).toHaveLength(2)
    expect(items.every((item) => item.periodName === '主周期')).toBe(true)
  })
})

describe('spend trend by dimension', () => {
  const names = createReferenceNameMaps({
    ...emptySubscriptionReferences(),
    providers: [
      {
        metadata: { name: 'p-a' },
        spec: { displayName: '供应商 A' },
      } as never,
      {
        metadata: { name: 'p-b' },
        spec: { displayName: '供应商 B' },
      } as never,
    ],
    categories: [
      {
        metadata: { name: 'c-video' },
        spec: { id: 'video', displayName: '视频' },
      } as never,
    ],
  })
  const subscriptions = [
    subscription('sub-a', { providerId: 'p-a' }),
    subscription('sub-b', { providerId: 'p-b' }),
  ]
  const plans = [
    {
      metadata: { name: 'plan-video' },
      spec: { name: '视频年费', categoryId: 'video' },
    },
  ] as unknown as Plan[]
  const periods = [
    period({
      name: '最新周期',
      subscriptionId: 'sub-a',
      planId: 'plan-video',
      startDate: '2026-11-01T00:00:00Z',
      status: 'active',
    }),
  ]
  const transactions = [
    transaction({
      status: 'completed',
      actualAmount: 100,
      currency: 'CNY',
      subscriptionId: 'sub-a',
      transactionTime: '2026-11-05T10:00:00Z',
    }),
    transaction({
      status: 'completed',
      actualAmount: 40,
      currency: 'CNY',
      subscriptionId: 'sub-b',
      transactionTime: '2026-11-08T10:00:00Z',
    }),
    transaction({
      status: 'refunded',
      actualAmount: -10,
      currency: 'CNY',
      subscriptionId: 'sub-a',
      transactionTime: '2026-11-09T10:00:00Z',
    }),
    transaction({
      status: 'completed',
      actualAmount: 8,
      currency: 'USD',
      subscriptionId: 'sub-a',
      transactionTime: '2026-11-09T10:00:00Z',
    }),
    transaction({
      status: 'pending',
      actualAmount: 999,
      currency: 'CNY',
      subscriptionId: 'sub-a',
      transactionTime: '2026-11-09T10:00:00Z',
    }),
    transaction({
      status: 'completed',
      actualAmount: 30,
      currency: 'CNY',
      subscriptionId: 'sub-a',
      transactionTime: '2026-09-05T10:00:00Z',
    }),
  ]

  it('splits settled amounts of one currency into provider segments', () => {
    const points = spendTrendByDimension(transactions, {
      currency: 'CNY',
      dimension: 'provider',
      months: 3,
      now: NOW,
      subscriptions,
      periods,
      plans,
      names,
    })

    expect(points.map((point) => point.key)).toEqual(['2026-09', '2026-10', '2026-11'])
    expect(points[2]).toMatchObject({ total: 130, transactionCount: 3 })
    expect(points[2]?.segments).toEqual([
      { key: 'p-a', label: '供应商 A', amount: 90, transactionCount: 2 },
      { key: 'p-b', label: '供应商 B', amount: 40, transactionCount: 1 },
    ])
    expect(points[0]?.segments).toEqual([
      { key: 'p-a', label: '供应商 A', amount: 30, transactionCount: 1 },
    ])
  })

  it('resolves category from the latest entitlement period plan', () => {
    const points = spendTrendByDimension(transactions, {
      currency: 'CNY',
      dimension: 'category',
      months: 1,
      now: NOW,
      subscriptions,
      periods,
      plans,
      names,
    })

    expect(points[0]?.segments).toEqual([
      { key: 'video', label: '视频', amount: 90, transactionCount: 2 },
      { key: '__uncategorized__', label: '未分类', amount: 40, transactionCount: 1 },
    ])
  })

  it('groups by plan and folds subscriptions without a plan into 未关联套餐', () => {
    const points = spendTrendByDimension(transactions, {
      currency: 'CNY',
      dimension: 'plan',
      months: 1,
      now: NOW,
      subscriptions,
      periods,
      plans,
      names,
    })

    expect(points[0]?.segments).toEqual([
      { key: 'plan-video', label: '视频年费', amount: 90, transactionCount: 2 },
      { key: '__unset__', label: '未关联套餐', amount: 40, transactionCount: 1 },
    ])
  })

  it('merges subscriptions that share the same plan into one segment', () => {
    const sharedPlans = [
      {
        metadata: { name: 'plan-premium' },
        spec: { name: '高级会员', categoryId: 'video' },
      },
    ] as unknown as Plan[]
    const sharedSubscriptions = [
      subscription('sub-x', { providerId: 'p-a' }),
      subscription('sub-y', { providerId: 'p-a' }),
    ]
    const sharedPeriods = [
      period({
        name: 'x 周期',
        subscriptionId: 'sub-x',
        planId: 'plan-premium',
        startDate: '2026-11-01T00:00:00Z',
        status: 'active',
      }),
      period({
        name: 'y 周期',
        subscriptionId: 'sub-y',
        planId: 'plan-premium',
        startDate: '2026-11-02T00:00:00Z',
        status: 'active',
      }),
    ]
    const sharedTransactions = [
      transaction({
        status: 'completed',
        actualAmount: 100,
        currency: 'CNY',
        subscriptionId: 'sub-x',
        transactionTime: '2026-11-05T10:00:00Z',
      }),
      transaction({
        status: 'completed',
        actualAmount: 50,
        currency: 'CNY',
        subscriptionId: 'sub-y',
        transactionTime: '2026-11-08T10:00:00Z',
      }),
    ]
    const points = spendTrendByDimension(sharedTransactions, {
      currency: 'CNY',
      dimension: 'plan',
      months: 1,
      now: NOW,
      subscriptions: sharedSubscriptions,
      periods: sharedPeriods,
      plans: sharedPlans,
      names,
    })

    expect(points[0]?.segments).toEqual([
      { key: 'plan-premium', label: '高级会员', amount: 150, transactionCount: 2 },
    ])
  })
})

describe('spend ranking', () => {
  const points: SpendTrendPoint[] = [
    {
      key: '2026-11',
      label: '11月',
      total: 60,
      transactionCount: 3,
      segments: [
        { key: 'a', label: 'A', amount: 30, transactionCount: 1 },
        { key: 'b', label: 'B', amount: 20, transactionCount: 1 },
        { key: 'c', label: 'C', amount: 10, transactionCount: 1 },
      ],
    },
    {
      key: '2026-12',
      label: '12月',
      total: 40,
      transactionCount: 2,
      segments: [
        { key: 'a', label: 'A', amount: 25, transactionCount: 1 },
        { key: 'd', label: 'D', amount: 15, transactionCount: 1 },
      ],
    },
  ]

  it('merges segments across months and folds the tail into other', () => {
    const rank = rankSpendByDimension(points, 2)
    expect(rank.map((entry) => entry.key)).toEqual(['a', 'b', '__other__'])
    expect(rank[0]).toMatchObject({ label: 'A', amount: 55, transactionCount: 2 })
    expect(rank[2]).toMatchObject({ label: '其他 (2)', amount: 25, transactionCount: 2 })
    expect(rank[0]?.share).toBeCloseTo(0.55, 6)
    expect(rank[2]?.share).toBeCloseTo(0.25, 6)
  })

  it('returns every dimension when the list is shorter than topN', () => {
    expect(rankSpendByDimension(points, 10)).toHaveLength(4)
  })
})

describe('daily spend heatmap', () => {
  const today = new Date(NOW.getFullYear(), NOW.getMonth(), NOW.getDate(), 12)
  const localTime = (offsetDays: number) =>
    new Date(today.getFullYear(), today.getMonth(), today.getDate() + offsetDays, 10).toISOString()
  const localDateKey = (date: Date) =>
    `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
  const transactions = [
    transaction({
      status: 'completed',
      actualAmount: 100,
      currency: 'CNY',
      transactionTime: localTime(0),
    }),
    transaction({
      status: 'completed',
      actualAmount: 20,
      currency: 'CNY',
      transactionTime: localTime(-1),
    }),
    transaction({
      status: 'completed',
      actualAmount: 5,
      currency: 'USD',
      transactionTime: localTime(0),
    }),
    transaction({
      status: 'pending',
      actualAmount: 999,
      currency: 'CNY',
      transactionTime: localTime(0),
    }),
  ]

  it('builds a weekly grid with levels, month labels and future placeholders', () => {
    const heatmap = dailySpendHeatmap(transactions, 'CNY', today, 3)
    expect(heatmap.weeks).toBe(3)
    expect(heatmap.cells).toHaveLength(21)
    expect(heatmap.maxAmount).toBe(100)
    expect(heatmap.monthLabels.length).toBeGreaterThan(0)
    expect(heatmap.monthLabels.every((label) => label.week >= 0 && label.week < 3)).toBe(true)

    const todayCell = heatmap.cells.find((cell) => cell.date === localDateKey(today))
    expect(todayCell).toMatchObject({
      amount: 100,
      transactionCount: 1,
      level: 4,
      future: false,
    })
    const yesterday = new Date(today.getFullYear(), today.getMonth(), today.getDate() - 1)
    expect(heatmap.cells.find((cell) => cell.date === localDateKey(yesterday))?.level).toBe(1)
    expect(heatmap.cells.some((cell) => cell.future)).toBe(true)
    expect(heatmap.cells.filter((cell) => cell.future).every((cell) => cell.level === 0)).toBe(true)
  })
})
