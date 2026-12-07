import { describe, expect, it } from 'vitest'
import type { Category } from '@/api/generated'
import { billingCycleLabel, calculateBillingCycleEnd } from '@/domain/billing'
import { currencyLabel, currencySymbol, normalizeCurrency } from '@/domain/currency'
import {
  BUSINESS_ID_RANDOM_LENGTH,
  createReferenceNameMaps,
  emptySubscriptionReferences,
  generateBusinessId,
  providerLabel,
  referenceLabel,
  toReferenceOptions,
} from '@/domain/references'
import { formatAmount } from '@/utils/amount'
import { matchesKeyword } from '@/utils/filter'

describe('billing domain', () => {
  it('provides all cycle labels and custom interval labels', () => {
    expect(billingCycleLabel('monthly')).toBe('每月')
    expect(billingCycleLabel('semi_annual')).toBe('每半年')
    expect(billingCycleLabel('one_time')).toBe('一次性付款')
    expect(billingCycleLabel('custom', 3, 'week')).toBe('每 3 周')
    expect(billingCycleLabel('custom', 45, 'day')).toBe('每 45 天')
    expect(billingCycleLabel(undefined)).toBe('未设置')
  })

  it('calculates entitlement end dates from fixed billing cycles', () => {
    const start = '2026-01-15T08:30'
    const cases = [
      { cycle: 'daily', expected: '2026-01-16T08:30' },
      { cycle: 'weekly', expected: '2026-01-22T08:30' },
      { cycle: 'monthly', expected: '2026-02-15T08:30' },
      { cycle: 'quarterly', expected: '2026-04-15T08:30' },
      { cycle: 'semi_annual', expected: '2026-07-15T08:30' },
      { cycle: 'yearly', expected: '2027-01-15T08:30' },
    ] as const

    for (const { cycle, expected } of cases) {
      expect(calculateBillingCycleEnd(start, { billingCycle: cycle })?.getTime()).toBe(
        new Date(expected).getTime(),
      )
    }
  })

  it('supports custom intervals and clamps calendar dates to the target month', () => {
    expect(
      calculateBillingCycleEnd('2026-01-01T08:30', {
        billingCycle: 'custom',
        customInterval: 3,
        customIntervalUnit: 'week',
      })?.getTime(),
    ).toBe(new Date('2026-01-22T08:30').getTime())
    expect(
      calculateBillingCycleEnd('2026-01-31T08:30', { billingCycle: 'monthly' })?.getTime(),
    ).toBe(new Date('2026-02-28T08:30').getTime())
    expect(
      calculateBillingCycleEnd('2024-02-29T08:30', { billingCycle: 'yearly' })?.getTime(),
    ).toBe(new Date('2025-02-28T08:30').getTime())
  })

  it('does not guess an end date for missing or non-fixed cycles', () => {
    expect(calculateBillingCycleEnd('2026-01-01T08:30')).toBeUndefined()
    expect(
      calculateBillingCycleEnd('2026-01-01T08:30', { billingCycle: 'irregular' }),
    ).toBeUndefined()
    expect(
      calculateBillingCycleEnd('2026-01-01T08:30', {
        billingCycle: 'custom',
        customInterval: 0,
        customIntervalUnit: 'day',
      }),
    ).toBeUndefined()
  })
})

describe('reference resources', () => {
  const visible = { spec: { id: 'software', displayName: '软件', hidden: false } }
  const hidden = { spec: { id: 'legacy', displayName: '旧分类', hidden: true } }
  const label = (item: { spec: { displayName: string } }) => item.spec.displayName

  it('hides hidden items for new forms but keeps current references when editing', () => {
    expect(toReferenceOptions([visible, hidden], undefined, label)).toEqual([
      { label: '软件', value: 'software' },
    ])
    expect(toReferenceOptions([visible, hidden], 'legacy', label)).toContainEqual({
      label: '旧分类',
      value: 'legacy',
    })
  })

  it('keeps a missing reference visible as its business ID', () => {
    expect(toReferenceOptions([visible], 'missing_id', label)).toContainEqual({
      label: 'missing_id',
      value: 'missing_id',
    })
  })

  it('resolves configured provider names and preserves legacy fallbacks', () => {
    const providerNames = new Map([['provider-id', '配置供应商']])
    expect(providerLabel(providerNames, 'provider-id', '旧供应商')).toBe('配置供应商')
    expect(providerLabel(providerNames, 'missing-id', '旧供应商')).toBe('旧供应商')
    expect(providerLabel(providerNames, 'missing-id')).toBe('missing-id')
    expect(providerLabel(providerNames, undefined, '旧供应商')).toBe('旧供应商')
    expect(providerLabel(providerNames, undefined, undefined, '—')).toBe('—')
  })

  it('indexes references by spec.id rather than metadata.name', () => {
    const category = {
      apiVersion: 'subscription.plugin.firefly.i/v1alpha1',
      kind: 'Category',
      metadata: { name: 'resource-name' },
      spec: { id: 'business_id', name: 'business', displayName: '业务分类' },
    } as Category
    const references = { ...emptySubscriptionReferences(), categories: [category] }
    const names = createReferenceNameMaps(references)
    expect(referenceLabel(names.categories, 'business_id')).toBe('业务分类')
    expect(referenceLabel(names.categories, 'resource-name')).toBe('resource-name')
    expect(referenceLabel(names.categories, undefined, '未分类')).toBe('未分类')
  })
})

describe('generated business IDs', () => {
  const kinds = ['Category', 'Model', 'BenefitType', 'PaymentMethod', 'Tag'] as const
  const prefixes: Record<(typeof kinds)[number], string> = {
    Category: 'category',
    Model: 'model',
    BenefitType: 'benefit_type',
    PaymentMethod: 'payment_method',
    Tag: 'tag',
  }

  it('uses a type prefix and a valid spec.id format for every resource kind', () => {
    for (const kind of kinds) {
      const id = generateBusinessId(kind)
      expect(id.startsWith(`${prefixes[kind]}_`)).toBe(true)
      expect(id).toMatch(/^[a-z][a-z0-9_]*$/)
      expect(id.length).toBeLessThanOrEqual(64)
    }
  })

  it('keeps the random part at a fixed length regardless of the prefix', () => {
    for (const kind of kinds) {
      const id = generateBusinessId(kind)
      expect(id.slice(`${prefixes[kind]}_`.length)).toHaveLength(BUSINESS_ID_RANDOM_LENGTH)
    }
  })

  it('generates a different ID on every call', () => {
    expect(generateBusinessId('Category')).not.toBe(generateBusinessId('Category'))
  })
})

describe('currency domain', () => {
  it('normalizes codes and falls back to CNY', () => {
    expect(normalizeCurrency(' usd ')).toBe('USD')
    expect(normalizeCurrency(undefined)).toBe('CNY')
    expect(normalizeCurrency('XYZ')).toBe('CNY')
    expect(currencyLabel('jpy')).toBe('日元')
    expect(currencySymbol('JPY')).toBe('JP¥')
    expect(currencySymbol('EUR')).toBe('€')
  })
})

describe('amount formatting', () => {
  it('formats with the matching currency symbol and two decimals', () => {
    expect(formatAmount(12.5)).toBe('¥12.50')
    expect(formatAmount(12.5, 'USD')).toBe('$12.50')
    expect(formatAmount(12.5, 'JPY')).toBe('JP¥12.50')
    expect(formatAmount(undefined, 'USD')).toBe('—')
    expect(formatAmount(Number.NaN)).toBe('—')
  })
})

describe('keyword filter', () => {
  it('matches any field case-insensitively and passes empty keywords', () => {
    expect(matchesKeyword(['腾讯视频', '视频', undefined], '视频')).toBe(true)
    expect(matchesKeyword(['Netflix', undefined], 'net')).toBe(true)
    expect(matchesKeyword(['腾讯视频'], '音乐')).toBe(false)
    expect(matchesKeyword([], '任意')).toBe(false)
    expect(matchesKeyword(['腾讯视频'], '   ')).toBe(true)
  })
})
