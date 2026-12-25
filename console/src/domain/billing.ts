import {
  PlanPriceBillingCycleEnum as BillingCycleValues,
  PlanPriceCustomIntervalUnitEnum as CustomIntervalUnitValues,
} from '@/api/generated'
import type {
  PlanPrice,
  PlanPriceBillingCycleEnum,
  PlanPriceCustomIntervalUnitEnum,
} from '@/api/generated'
import { localizedOptions, t } from '@/locales'

export type BillingCycle = PlanPriceBillingCycleEnum
export type CustomIntervalUnit = PlanPriceCustomIntervalUnitEnum

export const BILLING_CYCLE_OPTIONS: Array<{ label: string; value: BillingCycle }> = localizedOptions([
  { key: 'billing.cycle.weekly', value: BillingCycleValues.Weekly },
  { key: 'billing.cycle.monthly', value: BillingCycleValues.Monthly },
  { key: 'billing.cycle.quarterly', value: BillingCycleValues.Quarterly },
  { key: 'billing.cycle.semi_annual', value: BillingCycleValues.SemiAnnual },
  { key: 'billing.cycle.yearly', value: BillingCycleValues.Yearly },
  { key: 'billing.cycle.daily', value: BillingCycleValues.Daily },
  { key: 'billing.cycle.custom', value: BillingCycleValues.Custom },
  { key: 'billing.cycle.one_time', value: BillingCycleValues.OneTime },
  { key: 'billing.cycle.usage_based', value: BillingCycleValues.UsageBased },
  { key: 'billing.cycle.irregular', value: BillingCycleValues.Irregular },
])

export const CUSTOM_INTERVAL_UNIT_OPTIONS: Array<{
  label: string
  value: CustomIntervalUnit
}> = localizedOptions([
  { key: 'billing.unit.day', value: CustomIntervalUnitValues.Day },
  { key: 'billing.unit.week', value: CustomIntervalUnitValues.Week },
  { key: 'billing.unit.month', value: CustomIntervalUnitValues.Month },
  { key: 'billing.unit.year', value: CustomIntervalUnitValues.Year },
])

export function billingCycleLabel(
  cycle?: string,
  customInterval?: number,
  customIntervalUnit?: string,
): string {
  if (cycle === BillingCycleValues.Custom) {
    const unit = CUSTOM_INTERVAL_UNIT_OPTIONS.find((item) => item.value === customIntervalUnit)
    if (unit && customInterval && customInterval > 0) {
      return t('billing.cycle.every', { count: customInterval, unit: unit.label })
    }
    return t('billing.cycle.custom')
  }
  return BILLING_CYCLE_OPTIONS.find((item) => item.value === cycle)?.label || t('common.not_set')
}

type BillingCyclePlan = Pick<PlanPrice, 'billingCycle' | 'customInterval' | 'customIntervalUnit'>

export function calculateBillingCycleEnd(
  startDate: string,
  plan?: BillingCyclePlan,
): Date | undefined {
  if (!plan) return undefined

  const end = new Date(startDate)
  if (Number.isNaN(end.getTime())) return undefined

  switch (plan.billingCycle) {
    case BillingCycleValues.Daily:
      end.setDate(end.getDate() + 1)
      return end
    case BillingCycleValues.Weekly:
      end.setDate(end.getDate() + 7)
      return end
    case BillingCycleValues.Monthly:
      return addCalendarMonths(end, 1)
    case BillingCycleValues.Quarterly:
      return addCalendarMonths(end, 3)
    case BillingCycleValues.SemiAnnual:
      return addCalendarMonths(end, 6)
    case BillingCycleValues.Yearly:
      return addCalendarMonths(end, 12)
    case BillingCycleValues.Custom: {
      const interval = plan.customInterval
      if (!interval || !Number.isInteger(interval) || interval <= 0) return undefined

      switch (plan.customIntervalUnit) {
        case CustomIntervalUnitValues.Day:
          end.setDate(end.getDate() + interval)
          return end
        case CustomIntervalUnitValues.Week:
          end.setDate(end.getDate() + interval * 7)
          return end
        case CustomIntervalUnitValues.Month:
          return addCalendarMonths(end, interval)
        case CustomIntervalUnitValues.Year:
          return addCalendarMonths(end, interval * 12)
        default:
          return undefined
      }
    }
    default:
      return undefined
  }
}

function addCalendarMonths(date: Date, months: number): Date {
  const day = date.getDate()
  date.setDate(1)
  date.setMonth(date.getMonth() + months)
  const lastDay = new Date(date.getFullYear(), date.getMonth() + 1, 0).getDate()
  date.setDate(Math.min(day, lastDay))
  return date
}
